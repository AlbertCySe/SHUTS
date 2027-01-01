/** What can be changed in a profile: its name there, and the names in a request */
export const DETAILS = [
    { key: 'name', now: 'currentName', wanted: 'requestedName', label: 'Name' },
    { key: 'email', now: 'currentEmail', wanted: 'requestedEmail', label: 'Email' },
    { key: 'phoneNumber', now: 'currentPhone', wanted: 'requestedPhone', label: 'Phone number' },
];

export const changesOf = (request) => DETAILS.filter(({ now, wanted }) => request[now] !== request[wanted]);

/** "name", "name and email" or "name, email and phone number" */
export const changeNames = (request) => changesOf(request).map(({ label }) => label.toLowerCase()).join(', ').replace(/, ([^,]*)$/, ' and $1');
