import test, { after } from 'node:test'
import assert from 'node:assert/strict'
import { randomUUID } from 'node:crypto'
import { initializeApp, deleteApp } from 'firebase-admin/app'
import { getAuth } from 'firebase-admin/auth'
import { getFirestore } from 'firebase-admin/firestore'
import { options, processRequest } from './deletion.mjs'
import { requestDeletion } from '../web/delete-account/request.mjs'

const projectId = 'demo-doin'
const env = process.env
assert.equal(env.GCLOUD_PROJECT, projectId)
assert.equal(env.FIRESTORE_EMULATOR_HOST, '127.0.0.1:8080')
assert.equal(env.FIREBASE_AUTH_EMULATOR_HOST, '127.0.0.1:9099')
const api = 'http://127.0.0.1:9099/identitytoolkit.googleapis.com/v1'
const base = 'http://127.0.0.1:8080/v1/projects/demo-doin/databases/(default)/documents'
const local = (url, init) => fetch(url, { ...init, redirect: 'error', signal: AbortSignal.timeout(8000) })
assert.ok((await local('http://127.0.0.1:9099/')).ok)
assert.equal((await local(base + '/deletionRequests/probe')).status, 403)
// Both SDKs use emulator credentials when these exact loopback hosts are set.
// Refuse service-account files even though the local transports ignore them.
assert.ok(!env.GOOGLE_APPLICATION_CREDENTIALS)
const app = initializeApp({ projectId })
const auth = getAuth(app)
const db = getFirestore(app)
after(() => deleteApp(app))

async function user() {
  const res = await local(api + '/accounts:signUp?key=fake', {
    method: 'POST', headers: {'Content-Type':'application/json'},
    body: JSON.stringify({email: randomUUID()+'@example.invalid', password:randomUUID(), returnSecureToken:true})
  })
  assert.equal(res.status, 200)
  const {localId, idToken} = await res.json()
  return {uid: localId, token: idToken}
}
const request = uid => 'deletionRequests/' + uid
test('browser request requires the correct identity and cannot overwrite a pending request', async () => {
  const a = await user(), b = await user()
  await assert.rejects(requestDeletion(base,projectId,a.uid,b.token))
  await requestDeletion(base,projectId,a.uid,a.token)
  const receipt = await db.doc(request(a.uid)).get()
  assert.equal(receipt.get('status'),'pending')
  assert.ok(receipt.get('requestedAt').toMillis() > 0)
  await assert.rejects(requestDeletion(base,projectId,a.uid,a.token))
})
const doc = path => 'projects/demo-doin/databases/(default)/documents/' + path
async function client(token, path, method = 'GET', body) {
  const res = await local(base + path, {method, headers: {
    'Content-Type':'application/json', ...(token && {Authorization:'Bearer '+token})
  }, body: body && JSON.stringify(body)})
  return res.status
}
function submit({uid, token}, changes = {}, timestamp = true, extra = []) {
  const fields = {uid:{stringValue:uid}, status:{stringValue:'pending'}, ...changes}
  return client(token, ':commit', 'POST', {writes:[{
    update: {name:doc(request(uid)),fields},
    updateTransforms:timestamp ? [{fieldPath:'requestedAt', setToServerValue:'REQUEST_TIME'}] : []
  }, ...extra]})
}

test('CLI defaults to inspection and rejects unsafe targets and mixed hosts', () => {
  const config = {...env, DOIN_TARGET_UID:'synthetic'}
  const args = ['--project',projectId]
  assert.equal(options(args,config).apply,false)
  assert.throws(() => options([...args,'--apply'], config))
  assert.throws(() => options(args,{...config,DOIN_TARGET_UID:'a/b'}))
  assert.throws(() => options(args,{...config,FIREBASE_AUTH_EMULATOR_HOST:''}))
  assert.throws(() => options(['--project','other-project'],config))
  assert.throws(() => options([],config))
  const live = {DOIN_TARGET_UID:'synthetic',DOIN_CONFIRM_UID:'other'}
  assert.throws(() => options(['--project','example-only','--apply','--confirmProject','example-only'],live))
})

test('private, recent, exact create and immutable owner request', async () => {
  const a = await user(), b = await user()
  const path = '/' + request(a.uid)
  for (const token of [null, b.token]) {
    assert.equal(await submit({...a, token}),403)
    assert.equal(await client(token,path),403)
  }
  const stale = a.token.split('.')
  const claims = JSON.parse(Buffer.from(stale[1],'base64url'))
  claims.auth_time -= 601
  stale[1] = Buffer.from(JSON.stringify(claims)).toString('base64url')
  assert.equal(await submit({...a, token:stale.join('.')}),403)
  for (const bad of [{uid:{stringValue:b.uid}}, {status:{stringValue:'completed'}}, {extra:{booleanValue:true}}])
    assert.equal(await submit(a,bad),403)
  assert.equal(await submit(a,{},false),403)
  assert.equal(await submit(a,{requestedAt:{timestampValue:'2025-01-01T00:00:00Z'}},false),403)
  const change = {update:{name:doc('users/'+a.uid+'/tasks/stale'),fields:{}}}
  assert.equal(await submit(a,{},true,[change]),403)
  assert.equal(await submit(a),200)
  assert.equal(await client(a.token,path),200)
  assert.equal(await client(b.token,path),403)
  assert.equal(await client(a.token,'/deletionRequests'),403)
  assert.equal(await submit(a),403)
  assert.equal(await client(a.token,path,'DELETE'),403)
  assert.equal(await client(a.token,path,'PATCH',{fields:{status:{stringValue:'completed'}}}),403)
  for (const key of ['tasks/t','templates/t','focusSessions/s','settings/profile','settings/preferences']) {
    const target = '/users/'+a.uid+'/'+key
    assert.equal(await client(a.token,target,'PATCH',{fields:{}}),403)
    assert.equal(await client(a.token,target,'DELETE'),403)
  }
})

test('missing parent, nested data and markers, interruption, resume, isolation and stale device', async () => {
  const a = await user(), b = await user()
  const root = db.collection('users').doc(a.uid)
  const other = db.collection('users').doc(b.uid)
  await other.collection('tasks').doc('safe').set({safe:true})
  await assert.rejects(processRequest(db,auth,b.uid,true))
  const paths = ['tasks/t','focusSessions/f','templates/r','settings/profile','settings/preferences',
    'tasks/t/sub/nested','other/missing/deeper/only']
  for (const path of paths) await db.doc(root.path + '/' + path).set({deleted:true})
  // Cross the SDK's 5,000-name recursive-delete page boundary.
  for (let page=0;page<11;page++) {
    const batch = db.batch()
    for (let i=0;i<460;i++) batch.set(root.collection('tasks').doc('task'+page+'-'+i),{deleted:false})
    await batch.commit()
  }
  assert.equal(await submit(a),200)
  await processRequest(db,auth,a.uid)
  assert.equal((await root.collection('tasks').get()).size,5061)
  const ref = db.doc(request(a.uid))
  const interrupted = {
    getUser: uid => auth.getUser(uid),
    deleteUser: async () => {throw new Error('synthetic interruption')}
  }
  await assert.rejects(processRequest(db,interrupted,a.uid,true),/synthetic interruption/)
  assert.equal((await ref.get()).get('status'),'processing')
  assert.ok(await auth.getUser(a.uid))
  for (const path of paths) assert.equal((await db.doc(root.path + '/' + path).get()).exists,false)
  assert.equal((await root.collection('tasks').get()).size,0)
  assert.equal(await processRequest(db,auth,a.uid,true),'completed')
  assert.equal(await processRequest(db,auth,a.uid,true),'already completed')
  await assert.rejects(auth.getUser(a.uid),{code:'auth/user-not-found'})
  assert.deepEqual(Object.keys((await ref.get()).data()).sort(),['completedAt','status'])
  assert.equal(await client(a.token,'/users/'+a.uid+'/tasks/stale','PATCH',{fields:{}}),403)
  assert.ok(await auth.getUser(b.uid))
  assert.equal((await other.collection('tasks').doc('safe').get()).get('safe'),true)
})

test('resume after partial subtree deletion or Auth removal', async () => {
  const a = await user()
  assert.equal(await submit(a),200)
  const root = db.doc('users/'+a.uid)
  await root.set({x:true})
  await db.doc(root.path + '/' + 'tasks/t').set({x:true})
  await db.doc(root.path + '/' + 'tasks/t/child/x').set({x:true})
  await db.doc(root.path + '/' + 'tasks/t').delete()
  await auth.deleteUser(a.uid)
  assert.equal(await processRequest(db,auth,a.uid,true),'completed')
  assert.equal((await root.get()).exists,false)
  assert.equal((await db.doc(root.path + '/' + 'tasks/t/child/x').get()).exists,false)
})

test('fresh Google provider claim permitted, anonymous or missing auth_time denied', async () => {
  const a = await user()
  const [header, payload] = a.token.split('.')
  const claims = JSON.parse(Buffer.from(payload,'base64url'))
  const submitClaims = () => submit({...a,token:header+'.'+Buffer.from(JSON.stringify(claims)).toString('base64url')+'.'})
  claims.firebase.sign_in_provider = 'anonymous'
  assert.equal(await submitClaims(),403)
  claims.firebase.sign_in_provider = 'google.com'
  const time = claims.auth_time
  delete claims.auth_time
  assert.equal(await submitClaims(),403)
  claims.auth_time = time
  assert.equal(await submitClaims(),200)
})
