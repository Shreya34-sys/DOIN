import { requestDeletion } from './request.mjs'

// Public browser configuration only. Keep disabled until the operator is staffed.
const config = { project: '', apiKey: '', googleClientId: '', supportEmail: '' }
const element = id => document.getElementById(id)
const say = message => { element('notice').textContent = message }
const base = 'https://firestore.googleapis.com/v1/projects/' + config.project + '/databases/(default)/documents'
let identity, busy = false, expiry

function forget(message) {
  clearTimeout(expiry)
  identity = null
  element('who').textContent = ''
  element('passwordForm').reset()
  element('confirm').hidden = true
  element('ack').checked = false
  element('send').disabled = true
  say(message)
}

async function verify(method, body) {
  if (busy || identity || element('login').hidden) return
  busy = true
  element('password').value = ''
  say('Verifying…')
  try {
    const result = await fetch('https://identitytoolkit.googleapis.com/v1/accounts:' + method + '?key=' +
      encodeURIComponent(config.apiKey), {
        method: 'POST', redirect: 'error', cache: 'no-store', headers: {'Content-Type':'application/json'},
        body: JSON.stringify({...body, returnSecureToken:true})
      })
    if (!result.ok) throw new Error()
    const {localId, email, idToken} = await result.json()
    if (!localId || !email || !idToken) throw new Error()
    const status = await fetch(base + '/deletionRequests/' + encodeURIComponent(localId), {
      headers: {Authorization: 'Bearer ' + idToken}, redirect:'error', cache:'no-store'
    })
    if (status.ok) {
      const record = await status.json()
      element('login').hidden = true
      forget(record.fields.status.stringValue === 'completed' ? 'Account deleted.' : 'Deletion is already pending.')
      return
    }
    if (status.status !== 404) throw new Error()
    identity = {uid:localId, token:idToken}
    element('login').hidden = true
    element('confirm').hidden = false
    element('who').textContent = 'Delete the DOIN account for ' + email + '?'
    say('Check the account before continuing.')
    expiry = setTimeout(() => {
      forget('Verification expired. Sign in again.')
      element('login').hidden = false
    }, 240000)
  } catch {
    forget('Could not verify this account. Check your sign-in method and connection.')
  } finally { busy = false }
}

element('passwordForm').onsubmit = event => {
  event.preventDefault()
  verify('signInWithPassword', {email:element('email').value.trim(), password:element('password').value})
}
element('ack').onchange = () => { element('send').disabled = !element('ack').checked || busy }
element('cancel').onclick = () => {
  if (busy) return
  forget('Cancelled. No request was sent.')
  element('login').hidden = false
}
element('send').onclick = async () => {
  if (!identity || busy || !element('ack').checked) return
  busy = true
  clearTimeout(expiry)
  element('confirm').hidden = true
  say('Waiting for confirmation…')
  try {
    await requestDeletion(base, config.project, identity.uid, identity.token)
    forget('Request accepted. Deletion is pending. Contact support for updates.')
  } catch {
    forget('No confirmation received. Check your status by signing in again before retrying.')
    element('login').hidden = false
  } finally { busy = false }
}

if (Object.values(config).every(Boolean) && location.protocol === 'https:') {
  element('help').href = 'mailto:' + config.supportEmail
  element('login').hidden = false
  say('Verify your existing account to continue.')
  const script = document.createElement('script')
  script.src = 'https://accounts.google.com/gsi/client'
  script.onload = () => {
    google.accounts.id.initialize({client_id:config.googleClientId, callback:response => {
      if (response.credential) verify('signInWithIdp', {
        requestUri: location.origin, autoCreate:false,
        postBody:new URLSearchParams({id_token:response.credential, providerId:'google.com'}).toString()
      })
    }})
    google.accounts.id.renderButton(element('googleButton'), {type:'standard',theme:'outline'})
  }
  script.onerror = () => say('Google sign-in is unavailable. Please try again later or contact support.')
  document.head.appendChild(script)
}
