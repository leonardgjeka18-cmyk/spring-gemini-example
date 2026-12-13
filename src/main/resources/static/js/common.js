/**
 * Shared authentication, CSRF, navigation, and fetch utilities.
 */

export function getCookie(name) {
    const prefix = `${name}=`;
    const cookies = document.cookie ? document.cookie.split(';') : [];
    for (const rawCookie of cookies) {
        const trimmed = rawCookie.trim();
        if (trimmed.startsWith(prefix)) {
            return decodeURIComponent(trimmed.substring(prefix.length));
        }
    }
    return '';
}

export async function ensureCsrfToken() {
    let token = getCookie('XSRF-TOKEN');
    if (token) {
        return token;
    }
    try {
        const response = await fetch('/api/auth/csrf', { credentials: 'same-origin' });
        if (response.ok) {
            const data = await response.json();
            token = data.token || getCookie('XSRF-TOKEN') || '';
        }
    } catch {
        // Ignore and fall back to empty string
    }
    return token;
}

export async function extractErrorMessage(response) {
    try {
        const contentType = response.headers.get('content-type') || '';
        if (contentType.includes('application/problem+json') || contentType.includes('application/json')) {
            const body = await response.json();
            return body.detail || body.title || body.message || `Request failed (${response.status})`;
        }
        const text = await response.text();
        return text || `Request failed (${response.status})`;
    } catch {
        return `Request failed (${response.status})`;
    }
}

export async function apiFetch(url, options = {}) {
    const method = (options.method || 'GET').toUpperCase();
    const headers = new Headers(options.headers || {});

    if (!['GET', 'HEAD', 'OPTIONS', 'TRACE'].includes(method)) {
        const csrfToken = await ensureCsrfToken();
        if (csrfToken) {
            headers.set('X-XSRF-TOKEN', csrfToken);
        }
    }

    const response = await fetch(url, {
        ...options,
        method,
        headers,
        credentials: 'same-origin'
    });

    if (response.status === 401) {
        window.location.href = '/login.html';
        throw new Error('Authentication required. Redirecting to login.');
    }

    return response;
}

export async function wireCsrfForm(formElement) {
    if (!formElement) {
        return;
    }
    const input = formElement.querySelector('input[name="_csrf"]');
    if (!input) {
        return;
    }
    const initialToken = await ensureCsrfToken();
    if (initialToken) {
        input.value = initialToken;
    }
    formElement.addEventListener('submit', async (event) => {
        if (!input.value) {
            event.preventDefault();
            const token = await ensureCsrfToken();
            input.value = token;
            formElement.submit();
        }
    });
}

export async function initAuthenticatedNav() {
    const logoutForm = document.getElementById('logoutForm');
    if (logoutForm) {
        await wireCsrfForm(logoutForm);
    }

    const userBadge = document.getElementById('navUserBadge');
    if (!userBadge) {
        return null;
    }

    try {
        const response = await apiFetch('/api/auth/me');
        if (!response.ok) {
            return null;
        }
        const user = await response.json();
        const fullName = [user.firstName, user.lastName].filter(Boolean).join(' ').trim();
        userBadge.textContent = fullName ? `${fullName} (@${user.username})` : `@${user.username}`;
        return user;
    } catch (err) {
        console.error('Failed to load current user info:', err);
        return null;
    }
}
