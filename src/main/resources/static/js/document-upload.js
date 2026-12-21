const form = document.querySelector('#upload-form');
const fileInput = document.querySelector('#file');
const dropZone = document.querySelector('#drop-zone');
const fileLabel = document.querySelector('#file-label');
const fileHint = document.querySelector('#file-hint');
const submitButton = document.querySelector('#submit-button');
const errorMessage = document.querySelector('#form-error');
const result = document.querySelector('#result');

function showFile(file) {
    fileLabel.textContent = file.name;
    fileHint.textContent = `${(file.size / 1024).toFixed(1)} KB ready to be parsed and indexed`;
}

fileInput.addEventListener('change', () => fileInput.files[0] && showFile(fileInput.files[0]));
['dragenter', 'dragover'].forEach(event => dropZone.addEventListener(event, value => {
    value.preventDefault();
    dropZone.classList.add('dragging');
}));
['dragleave', 'drop'].forEach(event => dropZone.addEventListener(event, value => {
    value.preventDefault();
    dropZone.classList.remove('dragging');
}));
dropZone.addEventListener('drop', event => {
    const [file] = event.dataTransfer.files;
    if (!file) return;
    const transfer = new DataTransfer();
    transfer.items.add(file);
    fileInput.files = transfer.files;
    showFile(file);
});

async function waitForJob(job, headers) {
    while (job.status === 'QUEUED' || job.status === 'RUNNING') {
        await new Promise(resolve => setTimeout(resolve, 1000));
        const response = await fetch(`/api/v1/documents/jobs/${job.id}`, { headers });
        if (!response.ok) throw new Error('Indexing continues, but its status could not be loaded.');
        job = await response.json();
    }
    if (job.status === 'FAILED') throw new Error(job.error);
    return job;
}

form.addEventListener('submit', async event => {
    event.preventDefault();
    errorMessage.hidden = true;
    result.hidden = true;
    if (!form.reportValidity()) return;

    const data = new FormData(form);
    const permissions = data.get('permissions').split(',').map(value => value.trim()).filter(Boolean);
    data.delete('permissions');
    permissions.forEach(permission => data.append('permissions', permission));
    const accessToken = localStorage.getItem('rag-access-token');
    const headers = accessToken ? { Authorization: `Bearer ${accessToken}` } : {};
    submitButton.disabled = true;
    submitButton.querySelector('span').textContent = 'Indexing document…';
    try {
        const response = await fetch('/api/v1/documents/jobs', {
            method: 'POST',
            headers,
            body: data
        });
        let payload = await response.json().catch(() => ({}));
        if (response.status === 401) throw new Error('Open chat and sign in as an administrator, then upload again.');
        if (response.status === 403) throw new Error('Your account cannot index documents. Sign in as an administrator.');
        if (!response.ok) throw new Error(payload.message || 'The document could not be indexed. Please try again.');
        payload = await waitForJob(payload, headers);
        const update = payload.reindexed ? `Indexed ${payload.chunkCount} searchable chunk${payload.chunkCount === 1 ? '' : 's'}.` : 'No changes detected; the current version is already indexed.';
        const held = payload.quarantinedChunks ? ` ${payload.quarantinedChunks} part${payload.quarantinedChunks === 1 ? ' was' : 's were'} held for review because ${payload.quarantinedChunks === 1 ? 'it looks' : 'they look'} like instructions to an AI. An administrator must approve ${payload.quarantinedChunks === 1 ? 'it' : 'them'} before ${payload.quarantinedChunks === 1 ? 'it is' : 'they are'} used.` : '';
        result.textContent = `${payload.documentId} is ready. ${update}${held}`;
        result.hidden = false;
    } catch (error) {
        errorMessage.textContent = error.message;
        errorMessage.hidden = false;
    } finally {
        submitButton.disabled = false;
        submitButton.querySelector('span').textContent = 'Index document';
    }
});
