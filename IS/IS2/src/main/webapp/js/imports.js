const state = {offset: 0, size: 20};
const STATUS = {IN_PROGRESS: 'выполняется', SUCCESS: 'успешно', FAILED: 'ошибка'};

async function loadHistory() {
    const res = await fetch(`${API}/imports?${new URLSearchParams(state)}`);
    const data = await res.json();

    if (state.offset > 0 && state.offset >= data.total) {
        state.offset = Math.max(0, state.offset - state.size);
        return loadHistory();
    }

    const rows = document.getElementById('rows');
    rows.innerHTML = '';
    for (const op of data.items) {
        const tr = document.createElement('tr');
        tr.innerHTML = `
            <td>${op.id}</td>
            <td><span class="status status-${op.status}">${STATUS[op.status] ?? op.status}</span></td>
            <td>${escapeHtml(op.username)}</td>
            <td>${op.status === 'SUCCESS' ? op.addedCount : ''}</td>
            <td>${escapeHtml(op.fileName)}</td>
            <td>${formatDate(op.startedAt)}</td>
            <td>${formatDate(op.finishedAt)}</td>
            <td class="message">${escapeHtml(op.message ?? '')}</td>`;
        rows.appendChild(tr);
    }

    const last = Math.min(state.offset + state.size, data.total);
    document.getElementById('pageInfo').textContent = data.total ? `${state.offset + 1}–${last}` : '0';
    document.getElementById('totalInfo').textContent = `всего: ${data.total}`;
    document.getElementById('prev').disabled = state.offset === 0;
    document.getElementById('next').disabled = last >= data.total;
}

document.getElementById('uploadForm').onsubmit = async e => {
    e.preventDefault();
    const file = document.getElementById('file').files[0];
    if (!file) return;
    const btn = document.getElementById('uploadBtn');
    btn.disabled = true;
    document.getElementById('uploadResult').textContent = '';
    showErrors('uploadErrors', []);
    try {
        // файл уходит на сервер телом запроса как есть
        const res = await fetch(`${API}/imports?fileName=${encodeURIComponent(file.name)}`, {
            method: 'POST',
            headers: {'Content-Type': 'application/yaml'},
            body: file
        });
        if (res.ok) {
            const op = await res.json();
            document.getElementById('uploadResult').textContent =
                `Операция #${op.id}: добавлено объектов — ${op.addedCount}`;
            e.target.reset();
        } else {
            showErrors('uploadErrors', await readErrors(res));
        }
    } finally {
        btn.disabled = false;
        loadHistory();
    }
};

document.getElementById('prev').onclick = () => {
    state.offset = Math.max(0, state.offset - state.size);
    loadHistory();
};
document.getElementById('next').onclick = () => {
    state.offset += state.size;
    loadHistory();
};

userReady.then(u => {
    document.getElementById('historyTitle').textContent = u.role === 'ADMIN'
        ? 'История импорта — все пользователи'
        : 'История импорта — ваши операции';
});
loadHistory();
onDataChanged(loadHistory, 'imports');
