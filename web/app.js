async function fetchQuizzes(){ const res = await fetch('/api/quizzes'); return await res.json(); }

function el(tag, attrs={}, ...children){ const e=document.createElement(tag); for(let k in attrs) e.setAttribute(k,attrs[k]); for(let c of children) { if(typeof c==='string') e.appendChild(document.createTextNode(c)); else if(c) e.appendChild(c);} return e }

async function showList(){
  // render the list into #quizList
  const container = document.getElementById('quizList'); container.innerHTML='';
  const quizzes = await fetchQuizzes();
  window._quizList = quizzes; // cache
  window._selectedQuizId = null;
  quizzes.forEach(q => {
    const open = el('button',{'data-id':q.id,'class':'open-btn'}, 'Open');
    const item = el('div',{class:'quiz-item'}, el('h3',{}, q.title), open);
    open.addEventListener('click', ()=> { window._selectedQuizId = q.id; showQuiz(q.id); });
    container.appendChild(item);
  });
}

async function apiPost(path, body){
  const headers = {'Content-Type':'application/json'};
  if (window._token) headers['Authorization'] = 'Bearer ' + window._token;
  const res = await fetch(path, {method:'POST', headers, body: JSON.stringify(body)});
  return res;
}

// auth UI
// consolidated auth flows
async function loginFlow(promptForAdmin){
  const u = prompt('Username:'); if (!u) return null; const p = prompt('Password:'); if (p==null) return null;
  const r = await apiPost('/api/auth/login', {username:u,password:p});
  if (!r.ok) { alert('Login failed'); return null; }
  const j = await r.json(); window._token = j.token; window._username = j.username;
  // persist token and username so reload keeps session
  try { localStorage.setItem('quizapp.token', window._token); localStorage.setItem('quizapp.username', window._username); } catch(e){}
  setLoggedInUser(j.username);
  if (j.username === 'admin') document.body.classList.add('is-admin');
  return j;
}

async function signupFlow(){
  const u = prompt('Choose username:'); if (!u) return null; const p = prompt('Choose password:'); if (p==null) return null;
  const r = await apiPost('/api/auth/signup', {username:u,password:p});
  if (!r.ok) { const txt = await r.text(); alert('Signup failed: '+txt); return null; }
  const j = await r.json(); window._token = j.token; window._username = j.username;
  try { localStorage.setItem('quizapp.token', window._token); localStorage.setItem('quizapp.username', window._username); } catch(e){}
  setLoggedInUser(j.username); if (j.username === 'admin') document.body.classList.add('is-admin'); return j;
}

function setLoggedInUser(username){
  const disp = document.getElementById('userDisplay');
  const loginBtn = document.getElementById('loginBtn');
  const signupBtn = document.getElementById('signupBtn');
  const logoutBtn = document.getElementById('logoutBtn');
  if (username){ disp.textContent = username; disp.style.display='inline-block'; loginBtn.style.display='none'; signupBtn.style.display='none'; logoutBtn.style.display='inline-block'; }
  else { disp.style.display='none'; loginBtn.style.display='inline-block'; signupBtn.style.display='inline-block'; logoutBtn.style.display='none'; document.body.classList.remove('is-admin'); }
}

document.getElementById('logoutBtn').addEventListener('click', ()=>{ window._token=null; window._username=null; try { localStorage.removeItem('quizapp.token'); localStorage.removeItem('quizapp.username'); } catch(e){} setLoggedInUser(null); alert('Logged out'); });

// wire admin buttons (in case admin class is present these will be visible)
function wireAdminButtons(){
  if (wireAdminButtons._wired) return; wireAdminButtons._wired=true;
  document.getElementById('createQuizBtn').addEventListener('click', async ()=>{
    const title = prompt('Quiz title:'); if (!title) return; const res = await apiPost('/api/admin/create',{title}); if (!res.ok) { alert('Create failed'); return; } alert('Quiz created'); await showList();
  });
  document.getElementById('editTitleBtn').addEventListener('click', async ()=>{
    const id = window._selectedQuizId; if (!id) { alert('Select a quiz first (click Open)'); return; }
    const title = prompt('New title:'); if (!title) return; const res = await apiPost('/api/admin/updateTitle',{id,title}); if (!res.ok) { alert('Update failed'); return; } alert('Title updated'); await showList();
  });
  document.getElementById('deleteQuizBtn').addEventListener('click', async ()=>{
    const id = window._selectedQuizId; if (!id) { alert('Select a quiz first (click Open)'); return; }
    if (!confirm('Delete selected quiz?')) return; const res = await apiPost('/api/admin/delete',{id}); if (!res.ok) { alert('Delete failed'); return; } alert('Deleted'); await showList();
  });
  document.getElementById('addQuestionBtn').addEventListener('click', async ()=>{
    const id = window._selectedQuizId; if (!id) { alert('Select a quiz first (click Open)'); return; }
    const qtitle = prompt('Question title:'); if (!qtitle) return; const optCountRaw = prompt('How many options? (min 2)', '4'); const optCount = parseInt(optCountRaw); if (isNaN(optCount) || optCount<2) { alert('Invalid'); return; }
    const options = []; for (let i=0;i<optCount;i++){ const o = prompt('Option '+(i+1)+':'); if (o==null) return; options.push(o); }
    const corrRaw = prompt('Correct option indices (comma separated, 0-based):','0'); if (corrRaw==null) return; const correct = corrRaw.split(',').map(s=>parseInt(s.trim())).filter(n=>!isNaN(n));
    const res = await apiPost('/api/admin/addQuestion',{id, title:qtitle, options, correct}); if (!res.ok) { alert('Add question failed'); return; } alert('Question added'); await showList();
  });
  document.getElementById('removeQuestionBtn').addEventListener('click', async ()=>{
    const id = window._selectedQuizId; if (!id) { alert('Select a quiz first (click Open)'); return; }
    const idxRaw = prompt('Question index to remove (0-based):'); const idx = parseInt(idxRaw); if (isNaN(idx)) return; const res = await apiPost('/api/admin/removeQuestion',{id, index: idx}); if (!res.ok) { alert('Remove failed'); return; } alert('Removed'); await showList();
  });
}

document.getElementById('loginBtn').addEventListener('click', async ()=>{
  const res = await loginFlow(false); if (res) alert('Logged in as '+res.username);
});
document.getElementById('signupBtn').addEventListener('click', async ()=>{ const j = await signupFlow(); if (j) alert('Signed up and logged in as '+j.username); });

// Attempts and leaderboard UI
async function fetchAttempts(quizId){
  let url = '/api/attempts'; if (quizId) url += '?quizId=' + encodeURIComponent(quizId);
  const headers = {};
  if (window._token) headers['Authorization'] = 'Bearer ' + window._token;
  const res = await fetch(url, {headers}); if (!res.ok) return [];
  return await res.json();
}

async function showAttemptsPanel(quizId){
  const p = document.getElementById('attemptsPanel'); const list = document.getElementById('attemptsList'); p.style.display='block'; list.innerHTML='Loading...';
  const attempts = await fetchAttempts(quizId);
  if (!attempts || attempts.length===0) { list.innerHTML = '<div class="muted">No attempts found.</div>'; return; }
  // render as a table: timestamp | quizTitle | username | correct | total | percent
  list.innerHTML = '';
  const table = document.createElement('table'); table.className = 'attempts-table';
  const thead = document.createElement('thead'); thead.innerHTML = '<tr><th>Timestamp</th><th>Quiz</th><th>User</th><th>Correct</th><th>Total</th><th>Percent</th></tr>';
  table.appendChild(thead);
  const tbody = document.createElement('tbody');
  attempts.forEach(a => {
    const tr = document.createElement('tr');
    const ts = document.createElement('td'); ts.textContent = a.timestamp; tr.appendChild(ts);
    const qt = document.createElement('td'); qt.textContent = a.quizTitle || a.quizId; tr.appendChild(qt);
    const un = document.createElement('td'); un.textContent = a.username; tr.appendChild(un);
    const co = document.createElement('td'); co.textContent = a.correct; tr.appendChild(co);
    const to = document.createElement('td'); to.textContent = a.total; tr.appendChild(to);
    const pc = document.createElement('td'); pc.textContent = a.percent; tr.appendChild(pc);
    tbody.appendChild(tr);
  });
  table.appendChild(tbody);
  list.appendChild(table);
}

async function fetchLeaderboard(quizId, type='best', limit=10){
  const url = '/api/leaderboard?quizId=' + encodeURIComponent(quizId) + '&type=' + encodeURIComponent(type) + '&limit=' + limit;
  const res = await fetch(url); if (!res.ok) return [];
  return await res.json();
}

async function showLeaderboardPanel(quizId){
  const p = document.getElementById('leaderboardPanel'); const list = document.getElementById('leaderboardList'); p.style.display='block'; list.innerHTML='Loading...';
  if (!quizId) { list.innerHTML = '<div class="muted">Open a quiz and then view leaderboard for it.</div>'; return; }
  const data = await fetchLeaderboard(quizId);
  if (!data || data.length===0) { list.innerHTML = '<div class="muted">No leaderboard data.</div>'; return; }
  list.innerHTML=''; const ul = document.createElement('ol'); data.forEach(row => { const li = document.createElement('li'); li.textContent = `${row.username} — ${row.score} (avg ${row.avg})`; ul.appendChild(li); }); list.appendChild(ul);
}

document.getElementById('btnAttempts').addEventListener('click', async ()=>{
  if (!window._username) { alert('Please login to view your attempts'); return; }
  await showAttemptsPanel();
});
document.getElementById('btnLeaderboard').addEventListener('click', async ()=>{
  const id = window._selectedQuizId; await showLeaderboardPanel(id);
});

// modal wiring
function showWelcome(){ const m = document.getElementById('welcomeModal'); if (m) m.setAttribute('aria-hidden','false'); }
function hideWelcome(){ const m = document.getElementById('welcomeModal'); if (m) m.setAttribute('aria-hidden','true'); }
document.getElementById('modalLogin').addEventListener('click', async ()=>{ const j=await loginFlow(false); if (j) { hideWelcome(); alert('Welcome back, '+j.username); } });
document.getElementById('modalSignup').addEventListener('click', async ()=>{ const j=await signupFlow(); if (j) { hideWelcome(); alert('Welcome, '+j.username); } });
document.getElementById('modalGuest').addEventListener('click', ()=>{ hideWelcome(); alert('Continuing as guest'); showList(); });
document.getElementById('modalAdmin').addEventListener('click', async ()=>{ const j=await loginFlow(true); if (j && j.username==='admin') { hideWelcome(); alert('Admin access granted'); } else if (j) alert('Not admin'); });

// show welcome on load; do not call showList until modal dismissed
window.addEventListener('DOMContentLoaded', ()=>{ showWelcome(); wireAdminButtons(); });
// when modal is hidden, show list automatically
const observer = new MutationObserver((mut)=>{
  const m = document.getElementById('welcomeModal'); if (!m) return; if (m.getAttribute('aria-hidden')==='true') { showList(); }
});
const mm = document.getElementById('welcomeModal'); if (mm) observer.observe(mm, {attributes:true, attributeFilter:['aria-hidden']});

// show quiz modal helpers
function showQuizModal(){ const m = document.getElementById('quizModal'); if (m) m.setAttribute('aria-hidden','false'); }
function hideQuizModal(){ const m = document.getElementById('quizModal'); if (m) m.setAttribute('aria-hidden','true'); }
document.getElementById('closeQuiz').addEventListener('click', ()=>{ hideQuizModal(); });


async function showQuiz(id){
  // open quiz modal
  showQuizModal();
  const r = await fetch('/api/quizzes/' + id);
  if (!r.ok) { alert('Failed to load quiz'); return; }
  const payload = await r.json();
  document.getElementById('quiz-title').textContent = payload.title || 'Quiz';
  const form = document.getElementById('quiz-form'); form.innerHTML='';
  payload.questions.forEach((q, qi) => {
    const div = el('div',{class:'question'});
    div.appendChild(el('h3',{}, (qi+1)+'. '+q.title));
    // assume single-choice (radio) per question
    q.options.forEach((opt, oi) => {
      const id = `q${qi}_o${oi}`;
      const inp = el('input',{type:'radio',name:`q_${qi}`,id:id,'data-q':qi,'data-o':oi});
      const label = el('label',{for:id}, opt);
      div.appendChild(inp); div.appendChild(label); div.appendChild(el('br'));
    });
    form.appendChild(div);
  });
  const submit = el('button',{type:'button','class':'btn'}, 'Submit');
  submit.addEventListener('click', async (ev)=>{
    ev.preventDefault();
  const answers = [];
  const qcount = payload.questions.length;
  for (let i=0;i<qcount;i++) answers.push([]);
  form.querySelectorAll('input[type=radio]').forEach(rb=>{ if(rb.checked){ const qi=parseInt(rb.getAttribute('data-q')); const oi=parseInt(rb.getAttribute('data-o')); answers[qi].push(oi); } });
    if (!window._username) { alert('Please log in to submit an attempt (or sign up)'); return; }
    const resp = await fetch('/api/quizzes/'+payload.id+'/attempts',{method:'POST',headers:{'Content-Type':'application/json','Authorization': window._token?('Bearer '+window._token):''},body:JSON.stringify({username:window._username,answers})});
    const j = await resp.json();
  const resEl = document.getElementById('result');
  resEl.classList.remove('hidden');
  resEl.textContent = `Score: ${j.correct}/${j.total} (${j.percent}%)`;
  // disable inputs
  form.querySelectorAll('input').forEach(i=>i.disabled=true);
  submit.disabled = true;
  // refresh attempts panel if visible
  if (document.getElementById('attemptsPanel').style.display!=='none') await showAttemptsPanel(payload.id);
  });
  form.appendChild(submit);
}

document.getElementById('back').addEventListener('click', ()=> showList());
// on load rehydrate token
window.addEventListener('DOMContentLoaded', ()=>{
  try { const t = localStorage.getItem('quizapp.token'); const u = localStorage.getItem('quizapp.username'); if (t && u) { window._token = t; window._username = u; setLoggedInUser(u); if (u==='admin') document.body.classList.add('is-admin'); hideWelcome(); } } catch(e){}
  showList();
});
