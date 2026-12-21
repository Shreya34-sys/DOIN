// This is a client request only. Firestore rules enforce the UID, schema and fresh sign-in.
export async function requestDeletion(base, project, uid, token) {
  if (!uid || uid.includes('/') || !token) throw new Error('Invalid identity')
  const name = 'projects/' + project + '/databases/(default)/documents/deletionRequests/' + uid
  const response = await fetch(base + ':commit', {
    method: 'POST', redirect: 'error', cache: 'no-store',
    headers: { 'Content-Type': 'application/json', Authorization: 'Bearer ' + token },
    body: JSON.stringify({ writes: [{
      update: { name, fields: { uid: {stringValue: uid}, status: {stringValue: 'pending'} } },
      updateTransforms: [{ fieldPath: 'requestedAt', setToServerValue: 'REQUEST_TIME' }],
      currentDocument: { exists: false }
    }] })
  }).catch(() => null)
  if (response?.ok) return 'pending'

  // A concurrent request or a lost commit response may leave the immutable
  // request on the server even though this commit did not receive confirmation.
  return readStatus(base, uid, token)
}

export async function readStatus(base, uid, token) {
  if (!uid || uid.includes('/') || !token) throw new Error('Invalid identity')
  const status = await fetch(base + '/deletionRequests/' + encodeURIComponent(uid), {
    headers: { Authorization: 'Bearer ' + token },
    signal: AbortSignal.timeout(5000),
    redirect: 'error',
    cache: 'no-store'
  })
  if (!status.ok) throw new Error('Request not confirmed')
  const record = await status.json()
  const value = record.fields?.status?.stringValue
  if (!['pending', 'processing', 'completed'].includes(value) ||
      (value === 'completed' && !record.fields.completedAt?.timestampValue)) {
    throw new Error('Request status not confirmed')
  }
  return value
}
