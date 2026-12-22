import assert from 'node:assert/strict'
import { randomUUID } from 'node:crypto'

const project = 'demo-doin'
assert.equal(process.env.GCLOUD_PROJECT, project)
assert.equal(process.env.FIRESTORE_EMULATOR_HOST, '127.0.0.1:8080')
assert.equal(process.env.FIREBASE_AUTH_EMULATOR_HOST, '127.0.0.1:9099')
assert.ok(!process.env.GOOGLE_APPLICATION_CREDENTIALS)
assert.ok((await fetch('http://127.0.0.1:9099/', {redirect:'error'})).ok)
const base = 'http://127.0.0.1:8080/v1/projects/demo-doin/databases/(default)/documents/'
assert.equal((await fetch(base + 'deletionRequests/probe', {redirect:'error'})).status,403)
const owner = randomUUID()
const root = 'users/' + owner
const encode = data => Buffer.from(JSON.stringify(data)).toString('base64url')
let checks = 0

function authHeaders(uid, provider = 'custom') {
  const headers = { 'Content-Type': 'application/json' }
  if (uid) {
    const now = Math.floor(Date.now()/1000)
    const claims = {sub: uid, user_id: uid, aud: project, iat: now, exp: now+3600,
      iss: 'https://securetoken.google.com/' + project, auth_time: now, firebase: {sign_in_provider: provider}}
    headers.Authorization = 'Bearer ' + encode({alg:'none',typ:'JWT'}) + '.' + encode(claims) + '.'
  }
  return headers
}

async function check(uid, path, method, expected = 200) {
  const headers = authHeaders(uid)
  const body = method === 'PATCH' ? JSON.stringify({fields:{
    owner:{stringValue:uid || owner}, value:{integerValue:String(checks)}
  }}) : undefined
  const res = await fetch(base + path, {method, headers, body, redirect:'error'})
  assert.equal(res.status, expected, method+' status mismatch')
  checks++
}

for (const key of ['settings/profile','settings/preferences','tasks/t','focusSessions/f','templates/r']) {
  const path = root+'/'+key
  const list = path.split('/').slice(0,-1).join('/')
  for (const uid of ['other', null]) await check(uid,path,'PATCH',403)
  for (const op of ['PATCH','GET','PATCH']) await check(owner,path,op)
  await check(owner,list,'GET',key.startsWith('settings/') ? 403 : 200)
  for (const uid of ['other', null]) {
    for (const op of ['GET','PATCH','DELETE']) await check(uid,path,op,403)
    await check(uid,list,'GET',403)
  }
  await check(owner,path,'DELETE')
}
for (const uid of [owner,'other',null]) {
  await check(uid,'users','GET',403)
  for (const key of ['settings/bad','tasks/t/unknown/x','unknown/x']) {
    for (const op of ['GET','PATCH','DELETE']) await check(uid,root+'/'+key,op,403)
  }
}
// An earlier build submitted this exact request with a fresh login and a server timestamp.
const marker = 'deletionRequests/' + owner
const fields = { uid: {stringValue: owner}, status: {stringValue: 'pending'} }
for (const provider of ['password', 'google.com']) {
  const response = await fetch(base.slice(0, -1) + ':commit', {
    method: 'POST', redirect: 'error', headers: authHeaders(owner, provider),
    body: JSON.stringify({writes: [{
      update: {name: 'projects/' + project + '/databases/(default)/documents/' + marker, fields},
      updateTransforms: [{fieldPath: 'requestedAt', setToServerValue: 'REQUEST_TIME'}]
    }]})
  })
  assert.equal(response.status, 403, provider + ' must not be able to create a request')
  checks++
}

// Seed one prior lock through the loopback emulator only. Never unlock it for another client.
await check(owner, root + '/tasks/t', 'PATCH')
const seeded = await fetch(base + marker, {
  method: 'PATCH', redirect: 'error',
  headers: {'Content-Type': 'application/json', Authorization: 'Bearer owner'},
  body: JSON.stringify({fields})
})
assert.equal(seeded.status, 200)
await check(owner, marker, 'GET')
await check('other', marker, 'GET', 403)
await check(owner, 'deletionRequests', 'GET', 403)
for (const method of ['PATCH', 'DELETE']) await check(owner, marker, method, 403)
for (const key of ['settings/profile', 'settings/preferences', 'tasks/t', 'focusSessions/f', 'templates/r']) {
  for (const method of ['GET', 'PATCH', 'DELETE']) await check(owner, root + '/' + key, method, 403)
}
await check('other', 'users/other/tasks/t', 'PATCH')
await check('other', 'users/other/tasks/t', 'GET')
console.log(checks + ' access and isolation checks passed')
