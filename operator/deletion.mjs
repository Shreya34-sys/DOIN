import { initializeApp, deleteApp } from 'firebase-admin/app'
import { getAuth } from 'firebase-admin/auth'
import { getFirestore, Timestamp, FieldValue } from 'firebase-admin/firestore'
import { parseArgs } from 'node:util'
import { pathToFileURL } from 'node:url'

function requireSafe(condition) {
  if (!condition) throw new Error('Deletion guard failed')
}

export function options(args, env) {
  const { values } = parseArgs({ args, options: {
    project: { type: 'string' }, apply: { type: 'boolean', default: false },
    confirmProject: { type: 'string' }, watch: { type: 'boolean', default: false }
  } })
  const uid = env.DOIN_TARGET_UID
  const projectId = values.project
  requireSafe(typeof projectId === 'string' && /^[a-z][a-z0-9-]{4,28}[a-z0-9]$/.test(projectId))
  if (values.watch) {
    // Never widen a single-account command into a queue-wide operation.
    requireSafe(!uid && !env.DOIN_CONFIRM_UID && values.apply && values.confirmProject === projectId)
  } else {
    requireSafe(typeof uid === 'string' && /^[A-Za-z0-9_-]{1,128}$/.test(uid))
  }
  const emulator = projectId.startsWith('demo-')
  if (emulator || env.FIRESTORE_EMULATOR_HOST || env.FIREBASE_AUTH_EMULATOR_HOST) {
    requireSafe(projectId === 'demo-doin' && env.GCLOUD_PROJECT === projectId &&
      env.FIRESTORE_EMULATOR_HOST === '127.0.0.1:8080' &&
      env.FIREBASE_AUTH_EMULATOR_HOST === '127.0.0.1:9099')
  }
  if (values.apply && !values.watch) {
    requireSafe(values.confirmProject === projectId && env.DOIN_CONFIRM_UID === uid)
  }
  return { projectId, uid, apply: values.apply, watch: values.watch }
}

async function lookup(auth, uid) {
  try {
    return await auth.getUser(uid)
  } catch (error) {
    if (error.code !== 'auth/user-not-found') throw error
    return null
  }
}

function validate(snapshot, uid) {
  const data = snapshot.data()
  if (data?.status === 'completed') {
    requireSafe(data.completedAt instanceof Timestamp)
    return data
  }
  requireSafe(data?.uid === uid && Object.keys(data).length === 3 &&
    ['pending', 'processing'].includes(data.status) && data.requestedAt instanceof Timestamp)
  return data
}

function checkIdentity(user, request) {
  // Never apply an old request to a newly provisioned identity with a recycled UID.
  if (user) requireSafe(Date.parse(user.metadata.creationTime) <= request.requestedAt.toMillis())
}

async function verifyEmpty(root) {
  requireSafe(!(await root.get()).exists)
  for (const child of await root.listCollections()) {
    // listDocuments also sees missing ancestors of deeper subcollections.
    requireSafe((await child.listDocuments()).length === 0)
  }
}

export async function processRequest(db, auth, uid, apply = false) {
  requireSafe(typeof uid === 'string' && /^[A-Za-z0-9_-]{1,128}$/.test(uid))
  const ref = db.collection('deletionRequests').doc(uid)
  const root = db.collection('users').doc(uid)
  const request = validate(await ref.get(), uid)
  if (request.status === 'completed') return 'already completed'
  checkIdentity(await lookup(auth, uid), request)
  if (!apply) return 'dry run, eligible request'

  const matches = snapshot => {
    const data = validate(snapshot, uid)
    if (data.status === 'completed') return false
    requireSafe(data.requestedAt.isEqual(request.requestedAt))
    return true
  }
  const proceed = await db.runTransaction(async tx => {
    if (!matches(await tx.get(ref))) return false
    tx.update(ref, { status: 'processing' })
    return true
  })
  if (!proceed) return 'already completed'

  // The immutable request fences client writes throughout, including after completion.
  // Admin recursiveDelete pages descendant names and retries transient bulk writes.
  await db.recursiveDelete(root)
  await verifyEmpty(root)
  if (!matches(await ref.get())) return 'already completed'
  const user = await lookup(auth, uid)
  if (user) {
    checkIdentity(user, request)
    try { await auth.deleteUser(uid) }
    catch (error) { if (error.code !== 'auth/user-not-found') throw error }
  }
  requireSafe(await lookup(auth, uid) === null)
  await verifyEmpty(root)
  await db.runTransaction(async tx => {
    if (matches(await tx.get(ref))) {
      tx.set(ref, { status: 'completed', completedAt: FieldValue.serverTimestamp() })
    }
  })
  return 'completed'
}

// Run one supervised instance on a trusted host. The initial snapshot also
// resumes interrupted work. No credentials or queue reads belong in the app.
export async function watchRequests(db, auth, signal, retryMs = 5000) {
  const scheduled = new Set()
  const timers = new Set()
  let tail = Promise.resolve()
  let stopped = false
  function enqueue(uid, delay) {
    tail = tail.then(async () => {
      if (stopped) return
      try {
        await processRequest(db, auth, uid, true)
        scheduled.delete(uid)
      } catch {
        if (stopped) return
        console.warn('Deletion interrupted. Retrying with backoff.')
        const timer = setTimeout(() => {
          timers.delete(timer)
          enqueue(uid, Math.min(300000, delay * 2))
        }, delay)
        timers.add(timer)
      }
    })
  }
  const { promise, resolve, reject } = Promise.withResolvers()
  if (signal.aborted) return
  signal.addEventListener('abort', resolve, { once: true })
  const unsubscribe = db.collection('deletionRequests')
    .where('status', 'in', ['pending', 'processing']).onSnapshot(snapshot => {
      for (const { type, doc } of snapshot.docChanges()) {
        if (type === 'removed' || scheduled.has(doc.id)) continue
        scheduled.add(doc.id)
        enqueue(doc.id, retryMs)
      }
    }, reject)
  try {
    await promise
  } finally {
    stopped = true
    unsubscribe()
    signal.removeEventListener('abort', resolve)
    for (const timer of timers) clearTimeout(timer)
    await tail
  }
}

async function main() {
  const { projectId, uid, apply, watch } = options(process.argv.slice(2), process.env)
  const app = initializeApp({ projectId })
  try {
    if (watch) {
      const controller = new AbortController()
      process.once('SIGINT', () => controller.abort())
      process.once('SIGTERM', () => controller.abort())
      await watchRequests(getFirestore(app), getAuth(app), controller.signal)
    } else {
      console.log(await processRequest(getFirestore(app), getAuth(app), uid, apply))
    }
  } finally {
    await deleteApp(app)
  }
}

if (process.argv[1] && import.meta.url === pathToFileURL(process.argv[1]).href) {
  main().catch(() => {
    console.error('Stopped. Check target, confirmation, request and permissions. Reconcile before retrying.')
    process.exitCode = 1
  })
}
