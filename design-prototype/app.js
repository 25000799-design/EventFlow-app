/* ============================================================
   EventFlow Redesign Prototype — shared data + components
   Static sample data only; no backend connection.
   ============================================================ */

const TODAY = new Date(2026, 11, 2); // fixed "today" for demo stability

function d(dayOffset) {
    const x = new Date(TODAY);
    x.setDate(x.getDate() + dayOffset);
    return x;
}
function fmt(x, opts) { return x.toLocaleDateString('en-GB', opts); }

const DIVISION_COLORS = { high: 'high', medium: 'medium', low: 'low' };

/* ---------- Sample data modelled on the seeded EventFlow data ---------- */

const EVENTS = [
    {
        id: 1, name: 'Annual University Gala 2027', status: 'live',
        date: d(45), venue: 'Grand Ballroom, Hotel Meridien',
        description: "The flagship black-tie gala celebrating the university's 60th anniversary. 350 guests including alumni, faculty and industry partners.",
        groups: [
            { id: 1, name: 'Logistics', leader: 'Amir Hakim', members: ['AH', 'SL', 'WC'] },
            { id: 2, name: 'Publicity', leader: 'Nadia Rahman', members: ['NR', 'FA'] },
            { id: 3, name: 'Catering', leader: 'Kim Suriati', members: ['KS', 'JT'] },
        ],
        tasks: [
            { id: 1, group: 'Logistics', title: 'Confirm ballroom layout & stage dimensions', desc: 'Scale floor plan to fit 35 round tables', assignee: 'Amir Hakim', init: 'AH', color: 'c1', priority: 'high', status: 'inprogress', start: d(-6), due: d(1), attachment: null },
            { id: 2, group: 'Logistics', title: 'Rent LED wall and lighting rig', desc: 'Quotes from 3 vendors collected', assignee: 'Wei Chen', init: 'WC', color: 'c3', priority: 'medium', status: 'todo', start: d(2), due: d(9), attachment: 'vendor-quotes.xlsx' },
            { id: 3, group: 'Logistics', title: 'Arrange guest shuttle service', desc: 'Two 40-seater coaches from main campus', assignee: 'Sara Lim', init: 'SL', color: 'c2', priority: 'low', status: 'todo', start: d(10), due: d(20), attachment: null },
            { id: 4, group: 'Logistics', title: 'Book backup generator', desc: 'Vendor confirmed; awaiting signed SLA', assignee: 'Amir Hakim', init: 'AH', color: 'c1', priority: 'high', status: 'todo', start: d(-8), due: d(-1), attachment: null },
            { id: 5, group: 'Logistics', title: 'Print directional signage', desc: 'Bilingual signage, 24 pieces', assignee: 'Sara Lim', init: 'SL', color: 'c2', priority: 'low', status: 'done', start: d(-12), due: d(-2), attachment: null },
            { id: 6, group: 'Publicity', title: 'Launch Instagram teaser campaign', desc: 'Three posts per week until event week', assignee: 'Nadia Rahman', init: 'NR', color: 'c4', priority: 'high', status: 'inprogress', start: d(-9), due: d(4), attachment: null },
            { id: 7, group: 'Publicity', title: 'Design official gala invitation suite', desc: 'Print + digital e-card versions', assignee: 'Farid Aziz', init: 'FA', color: 'c5', priority: 'high', status: 'todo', start: d(-2), due: d(13), attachment: null },
            { id: 8, group: 'Publicity', title: 'Invite media partners', desc: 'Campus radio and alumni magazine', assignee: 'Nadia Rahman', init: 'NR', color: 'c4', priority: 'medium', status: 'todo', start: d(6), due: d(18), attachment: null },
            { id: 9, group: 'Publicity', title: 'Commission event photography team', desc: 'Two photographers + same-night editing', assignee: 'Farid Aziz', init: 'FA', color: 'c5', priority: 'medium', status: 'done', start: d(-25), due: d(-5), attachment: null },
            { id: 10, group: 'Catering', title: 'Finalize 5-course menu with hotel chef', desc: 'Include halal and vegetarian tracks', assignee: 'Kim Suriati', init: 'KS', color: 'c2', priority: 'high', status: 'inprogress', start: d(-3), due: d(6), attachment: 'menu-draft.pdf' },
            { id: 11, group: 'Catering', title: 'Collect guest dietary requirements', desc: 'Sync with registration portal', assignee: 'Josh Tan', init: 'JT', color: 'c1', priority: 'medium', status: 'todo', start: d(8), due: d(21), attachment: null },
            { id: 12, group: 'Catering', title: 'Coordinate dessert bar sponsorship', desc: 'Local patisserie interested', assignee: 'Kim Suriati', init: 'KS', color: 'c2', priority: 'low', status: 'done', start: d(-30), due: d(-8), attachment: null },
        ],
        activity: [
            { icon: 'updated', text: '<b>Sara Lim</b> moved <b>Print directional signage</b> to Done', time: '2 hours ago' },
            { icon: 'created', text: '<b>Kim Suriati</b> added task <b>Finalize 5-course menu with hotel chef</b>', time: '5 hours ago' },
            { icon: 'updated', text: '<b>Amir Hakim</b> uploaded <b>menu-draft.pdf</b> to Catering', time: 'Yesterday, 16:40' },
            { icon: 'created', text: '<b>Farid Aziz</b> was assigned <b>Design official gala invitation suite</b>', time: 'Yesterday, 11:02' },
            { icon: 'deleted', text: '<b>Nadia Rahman</b> removed a duplicate publicity task', time: '2 days ago' },
            { icon: 'updated', text: '<b>Josh Tan</b> joined the Catering division', time: '3 days ago' },
        ],
    },
    {
        id: 2, name: 'Charity Fundraising Night', status: 'upcoming',
        date: d(90), venue: 'University Amphitheatre',
        description: 'An evening of performances and auctions raising funds for the campus scholarship fund. Target: RM 100,000.',
        groups: [
            { id: 4, name: 'Logistics', leader: 'Hana Yusof', members: ['HY'] },
            { id: 5, name: 'Publicity', leader: 'Ravi Kumar', members: ['RK'] },
            { id: 6, name: 'Sponsorship', leader: 'Elena Wong', members: ['EW', 'ZI'] },
        ],
        tasks: [
            { id: 13, group: 'Logistics', title: 'Amphitheatre safety audit', desc: 'Fire exits and crowd capacity review', assignee: 'Hana Yusof', init: 'HY', color: 'c4', priority: 'high', status: 'todo', start: d(15), due: d(25), attachment: null },
            { id: 14, group: 'Publicity', title: 'Launch donation microsite', desc: 'With live donation tracker', assignee: 'Ravi Kumar', init: 'RK', color: 'c3', priority: 'medium', status: 'inprogress', start: d(-4), due: d(14), attachment: null },
            { id: 15, group: 'Sponsorship', title: 'Secure title sponsor', desc: 'Targeting regional bank', assignee: 'Elena Wong', init: 'EW', color: 'c2', priority: 'high', status: 'todo', start: d(5), due: d(30), attachment: 'sponsor-deck.pdf' },
            { id: 16, group: 'Sponsorship', title: 'Curate auction item list', desc: 'Minimum 12 items', assignee: 'Zack Idris', init: 'ZI', color: 'c1', priority: 'medium', status: 'todo', start: d(20), due: d(40), attachment: null },
        ],
        activity: [
            { icon: 'created', text: '<b>Elena Wong</b> uploaded <b>sponsor-deck.pdf</b> to Sponsorship', time: 'Yesterday, 09:15' },
            { icon: 'updated', text: '<b>Ravi Kumar</b> moved <b>Launch donation microsite</b> to In Progress', time: '3 days ago' },
        ],
    },
    {
        id: 3, name: 'Orientation Week 2027', status: 'completed',
        date: d(-30), venue: 'Main Campus Concourse',
        description: 'Week-long welcome programme for 2,000 incoming freshmen with booth fair, campus tours and club recruitments.',
        groups: [
            { id: 7, name: 'Logistics', leader: 'Aina Zahra', members: ['AZ', 'MR'] },
            { id: 8, name: 'Publicity', leader: 'Danial Q', members: ['DQ'] },
        ],
        tasks: [
            { id: 17, group: 'Logistics', title: 'Reserve concourse booth spaces', desc: '40 booths, power drops mapped', assignee: 'Aina Zahra', init: 'AZ', color: 'c5', priority: 'medium', status: 'done', start: d(-75), due: d(-50), attachment: null },
            { id: 18, group: 'Publicity', title: 'Print 500 orientation booklets', desc: 'Includes campus map and schedule', assignee: 'Danial Q', init: 'DQ', color: 'c4', priority: 'low', status: 'done', start: d(-60), due: d(-38), attachment: null },
            { id: 19, group: 'Logistics', title: 'Train 30 student facilitators', desc: 'Two sessions before week zero', assignee: 'Maryam R', init: 'MR', color: 'c3', priority: 'high', status: 'done', start: d(-45), due: d(-32), attachment: null },
        ],
        activity: [
            { icon: 'updated', text: '<b>Aina Zahra</b> closed all remaining Orientation Week tasks', time: '4 weeks ago' },
        ],
    },
];

/* ---------- derived stats ---------- */
function eventStats(ev) {
    const t = ev.tasks;
    return {
        total: t.length,
        done: t.filter(x => x.status === 'done').length,
        inprog: t.filter(x => x.status === 'inprogress').length,
        todo: t.filter(x => x.status === 'todo').length,
        overdue: t.filter(x => x.status !== 'done' && x.due < TODAY).length,
        members: ev.groups.reduce((a, g) => a + g.members.length, 0),
    };
}
function pct(ev) { const s = eventStats(ev); return s.total ? Math.round(s.done * 100 / s.total) : 0; }
function countdownDays(ev) { return Math.ceil((ev.date - TODAY) / 86400000); }

/* ---------- shared components ---------- */

function sidebarHTML(activePage, activeEventId, activeGroupId) {
    const links = [
        { page: 'events', href: 'index.html', icon: '◈', label: 'My Events' },
    ];
    const nav = links.map(l => `
        <a class="nav-item ${activePage === l.page ? 'active' : ''}" href="${l.href}">
            <span class="icon">${l.icon}</span> ${l.label}
        </a>`).join('');

    const tree = EVENTS.map(ev => {
        const children = ev.groups.map(g => `
            <a class="child ${activePage === 'group' && activeEventId === ev.id && activeGroupId === g.id ? 'active' : ''}"
               href="group.html?event=${ev.id}&group=${g.id}">·&nbsp; ${g.name}</a>`).join('');
        const pageChildActive = (activePage === 'dashboard' || activePage === 'gantt' || activePage === 'calendar') && activeEventId === ev.id;
        const expanded = activeEventId === ev.id ? 'open' : '';
        return `
        <div class="event-block">
            <button class="event-toggle ${expanded}" onclick="toggleEvent(this)">
                <span class="chev">▸</span>
                <span class="ev-dot ${ev.status}"></span>
                <span class="ev-name">${ev.name}</span>
                <span class="badge">${ev.groups.length}</span>
            </button>
            <div class="event-children ${expanded}">
                <a class="child page-link ${activePage === 'dashboard' && activeEventId === ev.id ? 'active' : ''}" href="dashboard.html?event=${ev.id}">◈ Overview</a>
                <a class="child page-link ${activePage === 'gantt' && activeEventId === ev.id ? 'active' : ''}" href="gantt.html?event=${ev.id}">▤ Timeline</a>
                <a class="child page-link ${activePage === 'calendar' && activeEventId === ev.id ? 'active' : ''}" href="calendar.html?event=${ev.id}">▦ Calendar</a>
                ${children}
            </div>
        </div>`;
    }).join('');

    return `
    <div id="sidebarOverlay" onclick="closeSidebar()" style="position:fixed;inset:0;background:rgba(37,23,17,.5);z-index:45;display:none"></div>
    <aside class="sidebar" id="appSidebar">
        <div class="brand">
            <div class="brand-mark">E</div>
            <div>
                <div class="brand-name">EventFlow</div>
                <div class="brand-sub">Atelier of Events</div>
            </div>
        </div>
        <div class="sidebar-scroll">
            <p class="nav-label">Main Menu</p>
            ${nav}
            <p class="nav-label">My Events</p>
            ${tree}
        </div>
        <div class="sidebar-foot">
            <div class="foot-avatar">A</div>
            <div class="foot-meta">
                <div class="foot-name">Aisya Rahman</div>
                <div class="foot-role">Event Director</div>
            </div>
        </div>
    </aside>`;
}

function bannerHTML() {
    return `<div class="proto-banner"><span class="dot"></span> UI/UX REDESIGN PROTOTYPE — design preview only, not connected to the live application</div>`;
}

function mobileBarHTML() {
    return `<div class="mobile-bar">
        <button onclick="openSidebar()" style="font-size:20px;color:inherit">☰</button>
        <span style="font-family:'Playfair Display',serif;font-size:17px">EventFlow</span>
        <span style="width:20px"></span>
    </div>`;
}

/* ---------- interactions ---------- */
function toggleEvent(btn) { btn.nextElementSibling.classList.toggle('open'); btn.classList.toggle('open'); }
function openSidebar() { document.getElementById('appSidebar').classList.add('mobile-open'); document.getElementById('sidebarOverlay').style.display = 'block'; }
function closeSidebar() { document.getElementById('appSidebar').classList.remove('mobile-open'); document.getElementById('sidebarOverlay').style.display = 'none'; }

let toastTimer;
function toast(msg) {
    let el = document.getElementById('protoToast');
    if (!el) { el = document.createElement('div'); el.id = 'protoToast'; el.className = 'toast'; document.body.appendChild(el); }
    el.innerHTML = msg;
    requestAnimationFrame(() => el.classList.add('show'));
    clearTimeout(toastTimer);
    toastTimer = setTimeout(() => el.classList.remove('show'), 2800);
}

function toggleCollapsible(id) { document.getElementById(id).classList.toggle('open'); }

/* task detail modal */
function openTaskModal(taskId, evId) {
    const ev = EVENTS.find(e => e.id == evId) || EVENTS[0];
    const t = ev.tasks.find(x => x.id == taskId);
    if (!t) return;
    document.getElementById('modalTitle').innerHTML = t.title;
    document.getElementById('modalBody').innerHTML = `
        <div class="modal-row"><span class="k">Event</span><span>${ev.name}</span></div>
        <div class="modal-row"><span class="k">Division</span><span>${t.group}</span></div>
        <div class="modal-row"><span class="k">Status</span><span>${statusChip(t.status)}</span></div>
        <div class="modal-row"><span class="k">Priority</span><span>${priorityChip(t.priority)}</span></div>
        <div class="modal-row"><span class="k">Assignee</span><span>${t.assignee}</span></div>
        <div class="modal-row"><span class="k">Window</span><span>${fmt(t.start, { day: 'numeric', month: 'short' })} → ${fmt(t.due, { day: 'numeric', month: 'short', year: 'numeric' })}</span></div>
        <div class="modal-row"><span class="k">Notes</span><span style="color:var(--taupe)">${t.desc || '—'}</span></div>
        ${t.attachment ? `<div class="modal-row"><span class="k">Attachment</span><span style="color:var(--coffee)">📎 ${t.attachment}</span></div>` : ''}
    `;
    document.getElementById('modalBackdrop').classList.add('show');
}
function closeModal() { document.getElementById('modalBackdrop').classList.remove('show'); }

function statusChip(s) {
    const map = { done: ['chip-done', '✓ Done'], inprogress: ['chip-inprogress', '◐ In Progress'], todo: ['chip-todo', '○ To Do'] };
    const [cls, label] = map[s];
    return `<span class="chip ${cls}">${label}</span>`;
}
function priorityChip(p) {
    const map = { high: ['chip-high', '⚠ High'], medium: ['chip-medium', '◆ Medium'], low: ['chip-low', '· Low'] };
    const [cls, label] = map[p];
    return `<span class="chip ${cls}">${label}</span>`;
}
function statusPill(s) {
    const map = { done: ['pill-done', 'Completed'], inprogress: ['pill-progress', 'In Progress'], todo: ['pill-todo', 'To Do'] };
    const [cls, label] = map[s];
    return `<span class="pill ${cls} pill-no-dot">${label}</span>`;
}
function deadlinePill(t) {
    if (t.status === 'done') return '';
    if (t.due < TODAY) return `<span class="pill pill-overdue">Overdue</span>`;
    const days = Math.ceil((t.due - TODAY) / 86400000);
    if (days <= 2) return `<span class="pill pill-soon">Due Soon</span>`;
    return '';
}

function modalHTML() {
    return `<div class="modal-backdrop" id="modalBackdrop" onclick="if(event.target===this)closeModal()">
        <div class="modal">
            <div class="modal-head">
                <div class="modal-title" id="modalTitle">Task</div>
                <button class="modal-close" onclick="closeModal()">✕</button>
            </div>
            <div class="modal-body" id="modalBody"></div>
        </div>
    </div>`;
}

function qs(name) {
    return new URLSearchParams(location.search).get(name);
}

function shell(activePage, activeEventId, activeGroupId, bodyHTML) {
    document.body.insertAdjacentHTML('afterbegin',
        bannerHTML() + mobileBarHTML() + sidebarHTML(activePage, activeEventId, activeGroupId));
    document.body.classList.add('with-sidebar');
    document.body.insertAdjacentHTML('beforeend', modalHTML() + `<div class="g-tip" id="gTip"></div>`);
    // expand active event's tree by default
}
