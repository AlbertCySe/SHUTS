// State
let allData = [];       // live positions and metadata from IoT simulator H2 DB
let trackingId = null;

// Clock
function updateClock() {
    const now = new Date();
    document.getElementById('clock').textContent =
        now.toLocaleDateString('en-IN') + '  ' + now.toLocaleTimeString('en-IN');
}
setInterval(updateClock, 1000);
updateClock();

// Fetch all data
async function fetchData() {
    try {
        // Fetch live positions and metadata from this simulator H2 DB
        const [simRes, statusRes] = await Promise.all([
            fetch('/api/simulation/vehicles'), fetch('/api/simulation/status')]);
        if (simRes.ok) {
            allData = await simRes.json();
        }
        if (statusRes.ok) renderConnection(await statusRes.json());

        renderStats();
        renderTable();
        document.getElementById('loading').style.display = 'none';
        document.getElementById('stat-sync').textContent = new Date().toLocaleTimeString('en-IN');
    } catch (e) {
        console.error('Fetch error:', e);
        renderConnection({ problem: 'The simulator does not answer. Is it still running?', waitingPings: 0 });
    }
}

function renderConnection(status) {
    const waiting = status.waitingPings > 30 ? ` · ${status.waitingPings} waiting` : '';
    document.getElementById('connection').classList.toggle('offline', !!status.problem);
    document.getElementById('connection-text').textContent = (status.problem ? 'NOT CONNECTED' : 'ONLINE') + waiting;
    const bar = document.getElementById('problem');
    bar.hidden = !status.problem;
    bar.textContent = status.problem ? `⚠️ ${status.problem}` : '';
}

function renderStats() {
    const running = allData.filter(v => v.iotStatus === 'RUNNING').length;
    const parked = allData.filter(v => v.iotStatus !== 'RUNNING').length;
    const onHW = allData.filter(v => v.isOnHighway).length;
    const speeds = allData.filter(v => v.speedKmH != null && v.iotStatus === 'RUNNING').map(v => v.speedKmH);
    const avgSpeed = speeds.length ? (speeds.reduce((a, b) => a + b, 0) / speeds.length).toFixed(1) : '—';

    document.getElementById('stat-total').textContent = allData.length;
    document.getElementById('stat-running').textContent = running;
    document.getElementById('stat-parked').textContent = parked;
    document.getElementById('stat-avg-speed').textContent = avgSpeed + ' km/h';
    document.getElementById('stat-highway').textContent = onHW;
}

function speedColor(s) {
    if (s == null) return '';
    if (s < 30) return 'speed-low';
    if (s < 80) return 'speed-mid';
    if (s < 120) return 'speed-high';
    return 'speed-danger';
}

function statusBadge(st, signalLost) {
    if (signalLost && st !== 'PARKED') return `<span class="status-badge status-break"><span class="status-dot"></span>No signal</span>`;
    if (!st || st === 'PARKED') return `<span class="status-badge status-parked"><span class="status-dot"></span>Parked</span>`;
    if (st === 'RUNNING' || st === 'DRIVING' || st === 'TRAFFIC' || st === 'STOPPED') return `<span class="status-badge status-running"><span class="status-dot"></span>Running</span>`;
    return `<span class="status-badge status-break"><span class="status-dot"></span>Break</span>`;
}

// Names come from users, so they must not be able to add HTML to the page
function esc(text) {
    return String(text ?? '').replace(/[&<>"']/g, c => `&#${c.charCodeAt(0)};`);
}

function renderTable() {
    const search = document.getElementById('search').value.toLowerCase();
    const filterStatus = document.getElementById('filter-status').value;

    const filtered = allData.filter(v => {
        const matchSearch = v.vehicleNumber.toLowerCase().includes(search)
            || v.ownerName.toLowerCase().includes(search)
            || (v.routeName || '').toLowerCase().includes(search);
        const matchStatus = filterStatus === 'all' || v.iotStatus === filterStatus
            || (filterStatus === 'RUNNING' && ['RUNNING','DRIVING','TRAFFIC','STOPPED'].includes(v.iotStatus));
        return matchSearch && matchStatus;
    });

    const tbody = document.getElementById('vehicle-tbody');
    if (filtered.length === 0) {
        tbody.innerHTML = `<tr><td colspan="11" class="no-data">No vehicles match your filter.</td></tr>`;
        return;
    }

    tbody.innerHTML = filtered.map((v, i) => `
        <tr>
            <td style="color:#475569">${i + 1}</td>
            <td class="vehicle-num">${esc(v.vehicleNumber)}</td>
            <td><span class="vehicle-type">${esc(v.vehicleType)}</span></td>
            <td class="owner-cell">${esc(v.ownerName)}</td>
            <td>${statusBadge(v.iotStatus, v.signalLost)}</td>
            <td class="speed-val ${speedColor(v.speedKmH)}">
                ${v.speedKmH != null ? Math.round(v.speedKmH) + ' km/h' : '—'}
            </td>
            <td class="route-name" title="${esc(v.routeName)}">${esc(v.routeName)}</td>
            <td class="coords">
                ${v.latitude != null ? v.latitude.toFixed(4) + ', ' + v.longitude.toFixed(4) : '—'}
            </td>
            <td class="${v.isOnHighway ? 'hw-yes' : 'hw-no'}">
                ${v.isOnHighway ? '🛣️ Yes' : 'No'}
            </td>
            <td class="ts-cell">
                ${v.timestamp ? new Date(v.timestamp).toLocaleTimeString('en-IN') : '—'}
            </td>
            <td>
                <button class="btn btn-primary btn-sm" onclick="openTrack(${v.vehicleId})">📡 Track</button>
                <button class="btn btn-sm ${v.iotStatus === 'RUNNING' ? 'btn-danger' : 'btn-primary'}"
                    onclick="control(${v.vehicleId}, '${v.iotStatus === 'RUNNING' ? 'stop' : 'start'}')">
                    ${v.iotStatus === 'RUNNING' ? '⏹ Stop' : '▶ Start'}</button>
            </td>
        </tr>
    `).join('');
}

// Track modal
function openTrack(id) {
    trackingId = id;
    document.getElementById('modal-msg').textContent = '';
    renderModal();
    document.getElementById('modal').classList.add('open');
}
function closeModal() {
    document.getElementById('modal').classList.remove('open');
    trackingId = null;
}

function renderModal() {
    const v = allData.find(x => x.vehicleId === trackingId);
    if (!v) return;
    document.getElementById('modal-title').textContent = `📡 Tracking: ${v.vehicleNumber}`;
    const driving = v.iotStatus === 'RUNNING';
    document.getElementById('modal-actions').innerHTML = [
        [driving ? 'stop' : 'start', driving ? '⏹ Stop' : '▶ Start', true],
        [v.signalLost ? 'restore-signal' : 'lose-signal', v.signalLost ? '📶 Restore signal' : '📵 Lose signal', v.iotStatus !== 'PARKED' || v.signalLost],
        ['jump', '⚡ Impossible jump', driving],
        ['detour', '↪️ Leave highway', driving],
    ].map(([action, label, enabled]) => `<button class="btn btn-primary btn-sm" ${enabled ? '' : 'disabled'}
        onclick="control(${v.vehicleId}, '${action}')">${label}</button>`).join('');
    document.getElementById('modal-body').innerHTML = `
        <div class="modal-stat">
            <div class="modal-stat-label">Vehicle Number</div>
            <div class="modal-stat-val">${esc(v.vehicleNumber)}</div>
        </div>
        <div class="modal-stat">
            <div class="modal-stat-label">Owner</div>
            <div class="modal-stat-val" style="color:#a78bfa">${esc(v.ownerName)}</div>
        </div>
        <div class="modal-stat">
            <div class="modal-stat-label">Type</div>
            <div class="modal-stat-val">${esc(v.vehicleType)}</div>
        </div>
        <div class="modal-stat">
            <div class="modal-stat-label">IoT Status</div>
            <div class="modal-stat-val">${statusBadge(v.iotStatus, v.signalLost)}</div>
        </div>
        <div class="modal-stat">
            <div class="modal-stat-label">Current Speed</div>
            <div class="modal-stat-val ${speedColor(v.speedKmH)}" style="font-size:28px">
                ${v.speedKmH != null ? Math.round(v.speedKmH) + ' km/h' : '—'}
            </div>
        </div>
        <div class="modal-stat">
            <div class="modal-stat-label">Route</div>
            <div class="modal-stat-val" style="font-size:14px; color:#cbd5e1">${esc(v.routeName)}<br>${v.routeKm} of ${v.routeLengthKm} km</div>
        </div>
        <div class="modal-stat">
            <div class="modal-stat-label">On Highway</div>
            <div class="modal-stat-val ${v.isOnHighway ? 'hw-yes' : 'hw-no'}">
                ${v.isOnHighway ? '🛣️ Yes' : '🏙️ Off-Highway'}
            </div>
        </div>
        <div class="modal-stat">
            <div class="modal-stat-label">Last Broadcast</div>
            <div class="modal-stat-val" style="font-size:13px; color:#94a3b8">
                ${v.timestamp ? new Date(v.timestamp).toLocaleString('en-IN') : '—'}
            </div>
        </div>
        <div class="modal-stat" style="grid-column: span 2">
            <div class="modal-stat-label">GPS Coordinates</div>
            <div class="modal-stat-val coords" style="font-size:15px; color:#fff">
                ${v.latitude != null ? `📍 ${v.latitude.toFixed(6)}, ${v.longitude.toFixed(6)}` : '—'}
            </div>
            ${v.latitude != null ? `<a href="https://www.google.com/maps?q=${v.latitude},${v.longitude}" target="_blank"
                style="display:inline-block; margin-top:8px; color:#667eea; font-size:12px; font-weight:600;">
                ↗ Open in Google Maps</a>` : ''}
        </div>
    `;
}

// Control buttons
async function startAll() {
    await fetch('/api/simulation/start-all', { method: 'POST' });
    await fetchData();
}
async function control(id, action) {
    const box = document.getElementById('modal-msg');
    try {
        const res = await fetch(`/api/simulation/vehicles/${id}/${action}`, { method: 'POST' });
        box.textContent = (await res.json()).message;
    } catch {
        box.textContent = 'The simulator does not answer.';
    }
    await fetchData();
    if (trackingId) renderModal();
}
async function stopAll() {
    await fetch('/api/simulation/stop-all', { method: 'POST' });
    await fetchData();
}

// ── Settings Drawer ────────────────────────────────────
let currentSettings = null;

function openSettings() {
    document.getElementById('settings-drawer').classList.add('open');
    document.getElementById('drawer-overlay').classList.add('open');
    loadSettings();
}
function closeSettings() {
    document.getElementById('settings-drawer').classList.remove('open');
    document.getElementById('drawer-overlay').classList.remove('open');
}

async function loadSettings() {
    document.getElementById('settings-form').innerHTML = '<div style="color:#64748b; font-size:13px;">Loading…</div>';
    try {
        const res = await fetch('/api/iot/settings');
        currentSettings = await res.json();
        renderSettingsForm();
    } catch {
        document.getElementById('settings-form').innerHTML = '<div style="color:#e74c3c; font-size:13px;">⚠️ Could not load settings.</div>';
    }
}

function numField(section, key, label, step) {
    const val = currentSettings[section]?.[key] ?? '';
    return `<label class="settings-field">
        <span>${label}</span>
        <input type="number" step="${step || 1}" value="${val}"
            onchange="setSetting('${section}','${key}',this.value)" />
    </label>`;
}
function section(title, fields) {
    return `<div class="settings-section">
        <div class="settings-section-title">${title}</div>
        <div class="settings-grid">${fields}</div>
    </div>`;
}

function renderSettingsForm() {
    document.getElementById('settings-form').innerHTML = [
        section('Speed', [
            numField('driving','minKmH','Driving from (km/h)'),
            numField('driving','maxKmH','to (km/h)'),
            numField('driving','trafficMinKmH','In traffic from (km/h)'),
            numField('driving','trafficMaxKmH','to (km/h)'),
        ].join('')),
        section('On the road (chance, 0 to 1)', [
            numField('driving','trafficChance','Traffic',0.01),
            numField('driving','stopChance','Standing still',0.01),
            numField('driving','detourChancePerMinute','Leaving the highway, per minute',0.01),
        ].join('')),
        section('Trips (chance at every check, 0 to 1)', [
            numField('trips','checkSeconds','Check every (seconds)'),
            numField('trips','startChance','New trip after arriving',0.01),
            numField('trips','breakChance','Taking a break',0.01),
            numField('trips','resumeChance','Ending a break',0.01),
        ].join('')),
        section('Intervals (ms)', [
            numField('intervals','moveMs','Move vehicles',100),
            numField('intervals','sendMs','Send GPS data',100),
            numField('intervals','saveMs','Save positions',100),
        ].join('')),
    ].join('');
}

function setSetting(section, key, value) {
    currentSettings[section][key] = Number(value);
}

async function saveSettings() {
    showDrawerMsg('', '');
    try {
        const res = await fetch('/api/iot/settings', {
            method: 'PUT',
            headers: {'Content-Type': 'application/json'},
            body: JSON.stringify(currentSettings)
        });
        if (res.ok) {
            currentSettings = await res.json();
            showDrawerMsg('✅ Settings saved successfully.', 'success');
        } else {
            showDrawerMsg('⚠️ ' + ((await res.json()).message || 'Could not save the settings.'), 'error');
        }
    } catch { showDrawerMsg('⚠️ Could not reach simulator.', 'error'); }
}

async function resetSettings() {
    showDrawerMsg('', '');
    try {
        const res = await fetch('/api/iot/settings/reset', { method: 'POST' });
        if (res.ok) {
            currentSettings = await res.json();
            renderSettingsForm();
            showDrawerMsg('✅ Defaults restored.', 'success');
        }
    } catch { showDrawerMsg('⚠️ Could not reset settings.', 'error'); }
}

function showDrawerMsg(text, type) {
    const el = document.getElementById('drawer-msg');
    el.innerHTML = text ? `<div class="drawer-msg ${type}">${esc(text)}</div>` : '';
    if (text) setTimeout(() => el.innerHTML = '', 4000);
}

// Auto-refresh every 3 seconds
fetchData();
setInterval(() => {
    fetchData();
    if (trackingId) renderModal();
}, 3000);
