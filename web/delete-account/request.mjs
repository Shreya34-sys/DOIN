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
  })
  if (!response.ok) throw new Error('Request not confirmed')
}
