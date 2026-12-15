document.getElementById('loginForm').onsubmit = async e => {
    e.preventDefault();
    const f = new FormData(e.target);
    const res = await fetch(`${API}/auth/login`, {
        method: 'POST',
        headers: {'Content-Type': 'application/json'},
        body: JSON.stringify({username: f.get('username'), role: f.get('role')})
    });
    if (res.ok) location.href = 'index.html';
    else showErrors('loginErrors', await readErrors(res));
};
