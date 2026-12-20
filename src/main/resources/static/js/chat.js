const form = document.querySelector('#chat-form');
const input = document.querySelector('#message');
const messages = document.querySelector('#messages');
const sendButton = document.querySelector('#send-button');
const greeting = messages.innerHTML;
const sessionList = document.querySelector('#session-list');
let currentSessionId = null;
let accessToken = localStorage.getItem('rag-access-token');
const authForm = document.querySelector('#auth-form');
const authStatus = document.querySelector('#auth-status');
const logout = document.querySelector('#logout');
const usernameInput = document.querySelector('#username');
const passwordInput = document.querySelector('#password');
let initializationPromise = Promise.resolve();
sendButton.disabled = true;

function authHeaders(json = false) {
    const headers = json ? {'Content-Type': 'application/json'} : {};
    if (accessToken) headers.Authorization = `Bearer ${accessToken}`;
    return headers;
}

function signedOut() {
    localStorage.removeItem('rag-access-token');
    accessToken = null;
    currentSessionId = null;
    authForm.hidden = false;
    logout.hidden = true;
    authStatus.hidden = false;
    authStatus.textContent = 'Sign in to start chatting';
    sendButton.disabled = true;
}

async function responseError(response, fallback) {
    const data = await response.json().catch(() => ({}));
    if (response.status === 401) {
        signedOut();
        return new Error('Your session expired. Please sign in again.');
    }
    return new Error(data.message || data.error || fallback);
}

function addMessage(text, type, sourceIds = []) {
    const message = document.createElement('div');
    message.className = `message ${type}`;
    message.innerHTML = `<div class="message-content"><div class="avatar">${type === 'user' ? 'You' : 'R'}</div><div><div class="bubble"></div></div></div>`;
    message.querySelector('.bubble').textContent = text;
    if (sourceIds.length) {
        const sources = document.createElement('div');
        sources.className = 'sources';
        sources.textContent = 'Sources: ';
        sourceIds.forEach(id => { const tag = document.createElement('span'); tag.textContent = id; sources.appendChild(tag); });
        message.querySelector('.bubble').parentElement.appendChild(sources);
    }
    messages.appendChild(message);
    messages.scrollTop = messages.scrollHeight;
    return message;
}

function resize() { input.style.height = 'auto'; input.style.height = `${Math.min(input.scrollHeight, 140)}px`; }
input.addEventListener('input', resize);
document.querySelectorAll('[data-question]').forEach(button => button.addEventListener('click', () => { input.value = button.dataset.question; resize(); input.focus(); }));
function renderMessages(history) {
    messages.innerHTML = '';
    if (!history.length) messages.innerHTML = greeting;
    history.forEach(item => addMessage(item.text, item.sender === 'user' ? 'user' : 'assistant', item.sourceDocumentIds || []));
    messages.scrollTop = messages.scrollHeight;
}

function renderSessions(sessions) {
    sessionList.innerHTML = '';
    if (!sessions.length) {
        sessionList.innerHTML = '<div class="session-empty">No chats yet</div>';
        return;
    }
    sessions.forEach(session => {
        const button = document.createElement('button');
        button.type = 'button';
        button.className = `session-item${session.id === currentSessionId ? ' active' : ''}`;
        button.textContent = session.title;
        button.title = session.title;
        button.addEventListener('click', () => loadSession(session.id).catch(error => addMessage(error.message, 'assistant')));
        sessionList.appendChild(button);
    });
}

async function refreshSessions() {
    const response = await fetch('/api/v1/chat/sessions', {headers: authHeaders()});
    if (!response.ok) throw await responseError(response, 'Could not load chat history.');
    renderSessions(await response.json());
}

async function createSession() {
    const response = await fetch('/api/v1/chat/sessions', {
        method: 'POST', headers: authHeaders(true), body: '{}'
    });
    if (!response.ok) throw await responseError(response, 'Could not create a new chat.');
    const session = await response.json();
    currentSessionId = session.id;
    renderMessages([]);
    await refreshSessions();
    input.focus();
}

async function loadSession(sessionId) {
    const response = await fetch(`/api/v1/chat/sessions/${sessionId}/messages`, {headers: authHeaders()});
    if (!response.ok) throw await responseError(response, 'Could not open that chat.');
    currentSessionId = sessionId;
    renderMessages(await response.json());
    await refreshSessions();
}

document.querySelector('#new-chat').addEventListener('click', () => createSession().catch(error => addMessage(error.message, 'assistant')));
document.querySelector('#clear-chat').addEventListener('click', () => createSession().catch(error => addMessage(error.message, 'assistant')));
form.addEventListener('submit', async event => {
    event.preventDefault();
    await initializationPromise;
    const message = input.value.trim();
    if (!message) return;
    addMessage(message, 'user'); input.value = ''; resize(); sendButton.disabled = true;
    const loading = addMessage('Searching your knowledge base…', 'assistant');
    try {
        const response = await fetch('/api/v1/chat', { method:'POST', headers:authHeaders(true), body:JSON.stringify({message, sessionId: currentSessionId}) });
        if (!response.ok) throw await responseError(response, 'I could not process that request.');
        const data = await response.json();
        loading.remove(); addMessage(data.answer, 'assistant', data.sourceDocumentIds || []);
        currentSessionId = data.sessionId || currentSessionId;
        await refreshSessions();
    } catch (error) { loading.remove(); addMessage(error.message, 'assistant'); }
    finally { sendButton.disabled = !accessToken; input.focus(); }
});

async function initialize() {
    if (!accessToken) {
        authStatus.hidden = false;
        authStatus.textContent = 'Sign in to start chatting';
        return;
    }
    try {
        const response = await fetch('/api/v1/chat/sessions', {headers: authHeaders()});
        if (!response.ok) throw await responseError(response, 'Could not load your chat history.');
        const sessions = await response.json();
        if (sessions.length) {
            currentSessionId = sessions[0].id;
            renderSessions(sessions);
            await loadSession(currentSessionId);
        } else {
            await createSession();
        }
        sendButton.disabled = false;
    } catch (error) {
        renderSessions([]);
        addMessage(error.message, 'assistant');
    }
}

authForm.addEventListener('submit', async event => {
    event.preventDefault();
    try {
        const response = await fetch('/api/auth/login', {
            method: 'POST', headers: {'Content-Type': 'application/json'},
            body: JSON.stringify({username: usernameInput.value, password: passwordInput.value})
        });
        if (response.status === 429) throw new Error('Too many failed attempts. Please try again later.');
        if (!response.ok) throw new Error('Invalid username or password.');
        const data = await response.json();
        accessToken = data.accessToken;
        localStorage.setItem('rag-access-token', accessToken);
        authForm.hidden = true;
        authStatus.hidden = false;
        logout.hidden = false;
        authStatus.textContent = `${data.username} (${data.roles.join(', ')})`;
        initializationPromise = initialize();
        await initializationPromise;
    } catch (error) { authStatus.hidden = false; authStatus.textContent = error.message; }
});

logout.addEventListener('click', async () => {
    // Sign out locally even if the server cannot be reached.
    await fetch('/api/auth/logout', {method: 'POST', headers: authHeaders()}).catch(() => {});
    signedOut();
    authStatus.textContent = 'Signed out';
    renderMessages([]);
    renderSessions([]);
});

if (accessToken) {
    authForm.hidden = true;
    authStatus.hidden = false;
    logout.hidden = false;
}
initializationPromise = initialize();
