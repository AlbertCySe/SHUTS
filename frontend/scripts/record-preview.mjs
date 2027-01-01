// Records the sample data of the preview website (src/preview). Needs a running demo with the simulator:
//   start-project.bat /demo      best with a fresh demo-data folder, some minutes after the start
//   node scripts/record-preview.mjs [address of the backend]
import { writeFileSync, mkdirSync } from 'node:fs';
import { fileURLToPath } from 'node:url';

const BACKEND = `${process.argv[2] ?? 'http://127.0.0.1:8080'}/api`;
const FOLDER = fileURLToPath(new URL('../src/preview/data/', import.meta.url));

// Every address ends up in a public website, so nothing but the demo may be recorded
const accounts = await fetch(`${BACKEND}/auth/demo`).then((r) => (r.status === 200 ? r.json() : null));
if (!accounts) throw new Error('This backend is not in demo mode. Only the demo may be recorded.');

const pad = (n) => String(n).padStart(2, '0');
const d = new Date();
const recordedAt = `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())}T${pad(d.getHours())}:${pad(d.getMinutes())}:${pad(d.getSeconds())}`;

const save = (name, answers) => {
    const text = JSON.stringify({ recordedAt, answers });
    writeFileSync(`${FOLDER}${name}.json`, `${text}\n`);
    console.log(`${name}: ${Object.keys(answers).length} answers, ${Math.round(text.length / 1024)} KB`);
};

/** Logs in and returns a function that asks for an address and remembers the answer */
const recorder = async (role) => {
    const { email, password } = accounts.find((a) => a.role === role);
    const first = await fetch(`${BACKEND}/auth/me`);
    const xsrf = first.headers.getSetCookie().find((c) => c.startsWith('XSRF-TOKEN=')).split(';')[0];
    const login = await fetch(`${BACKEND}/auth/login`, {
        method: 'POST', body: JSON.stringify({ email, password }),
        headers: { 'Content-Type': 'application/json', Cookie: xsrf, 'X-XSRF-TOKEN': xsrf.split('=')[1] },
    });
    if (!login.ok) throw new Error(`The login of the demo ${role} failed: ${login.status}`);
    const cookie = login.headers.getSetCookie().find((c) => c.startsWith('JSESSIONID=')).split(';')[0];
    const answers = { '/auth/me': await login.json() };
    const record = async (path, as = path) => {
        const response = await fetch(BACKEND + path, { headers: { Cookie: cookie } });
        if (!response.ok) throw new Error(`${path}: ${response.status}`);
        answers[as] = await response.json();
        return answers[as];
    };
    return { answers, record };
};

mkdirSync(FOLDER, { recursive: true });
save('guest', { '/auth/demo': accounts });

const user = await recorder('user');
const id = user.answers['/auth/me'].userId;
for (const path of [`/wallets/user/${id}`, `/wallets/user/${id}/transactions`, `/wallets/user/${id}/recharge-requests`,
    `/bills/user/${id}`, `/users/${id}`, `/users/${id}/vehicles`, `/profile-requests/user/${id}`, `/vehicle-requests/user/${id}`,
    `/notifications/user/${id}`, `/highway-usage/user/${id}/current-month`, `/highway-usage/user/${id}/trips?limit=10`]) {
    await user.record(path);
}
for (const month of await user.record(`/highway-usage/user/${id}/trips/months`)) {
    await user.record(`/highway-usage/user/${id}/trips?month=${month}`);
}
save('user', user.answers);

const admin = await recorder('admin');
await admin.record('/admin/requests');
await admin.record('/admin/highways');
for (const { months } of [await admin.record('/admin/bills')]) {
    for (const month of months) {
        await admin.record(`/admin/bills?month=${month}`);
        await admin.record(`/admin/bills/unbilled?month=${month}`);
    }
}
for (const { userId } of await admin.record('/admin/users')) await admin.record(`/admin/users/${userId}/bills`);
const roads = new Set();
for (const { vehicleId } of await admin.record('/admin/vehicles')) {
    if (!vehicleId) continue; // it still waits for approval
    const details = await admin.record(`/admin/vehicles/${vehicleId}?trips=1000`, `/admin/vehicles/${vehicleId}`);
    JSON.stringify(details, (key, value) => { if (key === 'highwayId' && value) roads.add(value); return value; });
}
for (const highwayId of roads) await admin.record(`/highways/${highwayId}/road`);
save('admin', admin.answers);
