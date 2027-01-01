import { useState } from 'react';

/** Logging out needs the server, so it can fail. `problem` then says so. */
export default function useLogOut(onLogout) {
    const [problem, setProblem] = useState('');
    const logOut = () => {
        setProblem('');
        onLogout().catch(() => setProblem('Could not log out because the server does not answer. Try again in a moment.'));
    };
    return { logOut, problem, reset: () => setProblem('') };
}
