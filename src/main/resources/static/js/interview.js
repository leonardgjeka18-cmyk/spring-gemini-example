import { apiFetch, extractErrorMessage, initAuthenticatedNav } from '/js/common.js';

const interviewErrorEl = document.getElementById('interviewError');
const setupForm = document.getElementById('setupForm');
const jobTitleInput = document.getElementById('jobTitle');
const interviewTypeSelect = document.getElementById('interviewType');
const generateQuestionsBtn = document.getElementById('generateQuestionsBtn');

const questionsSection = document.getElementById('questionsSection');
const activeSessionMeta = document.getElementById('activeSessionMeta');
const answersForm = document.getElementById('answersForm');
const questionsList = document.getElementById('questionsList');
const submitAnswersBtn = document.getElementById('submitAnswersBtn');

const resultSection = document.getElementById('resultSection');
const resultSourceBadge = document.getElementById('resultSourceBadge');
const resultTitle = document.getElementById('resultTitle');
const resultMeta = document.getElementById('resultMeta');
const resultScore = document.getElementById('resultScore');
const resultOverallFeedback = document.getElementById('resultOverallFeedback');
const resultBreakdown = document.getElementById('resultBreakdown');

const historyList = document.getElementById('historyList');
const historyStatus = document.getElementById('historyStatus');
const refreshHistoryBtn = document.getElementById('refreshHistoryBtn');

let currentInterview = null;

function showError(message) {
    if (!message) {
        interviewErrorEl.classList.add('hidden');
        interviewErrorEl.textContent = '';
        return;
    }
    interviewErrorEl.textContent = message;
    interviewErrorEl.classList.remove('hidden');
}

function renderQuestionsForm(data) {
    currentInterview = {
        jobTitle: data.jobTitle,
        interviewType: data.interviewType,
        questions: data.questions
    };

    activeSessionMeta.textContent = `${data.jobTitle} • ${data.interviewType} Interview`;
    questionsList.innerHTML = '';

    data.questions.forEach((questionText, idx) => {
        const card = document.createElement('div');
        card.className = 'p-4 rounded-xl bg-slate-50 border border-slate-200 space-y-2';

        const label = document.createElement('label');
        label.className = 'block text-sm font-semibold text-slate-900';
        label.htmlFor = `answer-${idx}`;
        label.textContent = `Question ${idx + 1}: ${questionText}`;

        const textarea = document.createElement('textarea');
        textarea.id = `answer-${idx}`;
        textarea.name = `answer-${idx}`;
        textarea.rows = 3;
        textarea.required = true;
        textarea.maxLength = 5000;
        textarea.placeholder = 'Write your interview response here...';
        textarea.className = 'w-full px-3 py-2 border border-slate-300 rounded-lg bg-white text-sm focus:ring-indigo-500 focus:border-indigo-500';

        card.appendChild(label);
        card.appendChild(textarea);
        questionsList.appendChild(card);
    });

    questionsSection.classList.remove('hidden');
    questionsSection.scrollIntoView({ behavior: 'smooth', block: 'start' });
}

function renderSessionDetails(session, sourceLabel) {
    resultSourceBadge.textContent = sourceLabel;
    resultTitle.textContent = session.jobTitle;
    const timestamp = session.createdAt ? new Date(session.createdAt).toLocaleString() : 'Just now';
    resultMeta.textContent = `${session.interviewType} • Saved ${timestamp}`;
    resultScore.textContent = `${session.overallScore ?? 0} / 100`;

    if (session.overallFeedbackHtml) {
        resultOverallFeedback.innerHTML = session.overallFeedbackHtml;
    } else {
        resultOverallFeedback.textContent = session.overallFeedback || '';
    }

    resultBreakdown.innerHTML = '';
    const questions = session.questions || [];
    const answers = session.answers || [];
    const feedback = session.questionFeedback || [];

    questions.forEach((q, idx) => {
        const item = document.createElement('div');
        item.className = 'p-4 rounded-xl border border-slate-200 bg-slate-50 space-y-2 text-sm';

        const qTitle = document.createElement('p');
        qTitle.className = 'font-semibold text-slate-900';
        qTitle.textContent = `Q${idx + 1}: ${q}`;

        const ansLabel = document.createElement('p');
        ansLabel.className = 'text-xs font-semibold uppercase tracking-wide text-slate-500';
        ansLabel.textContent = 'Your Answer';

        const ansText = document.createElement('p');
        ansText.className = 'text-slate-800 whitespace-pre-wrap bg-white p-2.5 rounded-lg border border-slate-200';
        ansText.textContent = answers[idx] || '';

        const fbLabel = document.createElement('p');
        fbLabel.className = 'text-xs font-semibold uppercase tracking-wide text-emerald-700';
        fbLabel.textContent = 'Coach Feedback';

        const fbText = document.createElement('p');
        fbText.className = 'text-slate-800 bg-emerald-50 p-2.5 rounded-lg border border-emerald-200';
        fbText.textContent = feedback[idx] || '';

        item.append(qTitle, ansLabel, ansText, fbLabel, fbText);
        resultBreakdown.appendChild(item);
    });

    resultSection.classList.remove('hidden');
    resultSection.scrollIntoView({ behavior: 'smooth', block: 'start' });
}

async function loadSessionDetail(sessionId) {
    showError(null);
    try {
        const response = await apiFetch(`/api/interviews/sessions/${encodeURIComponent(sessionId)}`);
        if (!response.ok) {
            throw new Error(await extractErrorMessage(response));
        }
        const detail = await response.json();
        renderSessionDetails(detail, 'Saved Session Details');
    } catch (err) {
        showError(`Failed to load session details: ${err.message}`);
    }
}

async function deleteSession(sessionId, button) {
    if (!window.confirm('Delete this saved practice session?')) {
        return;
    }
    button.disabled = true;
    try {
        const response = await apiFetch(`/api/interviews/sessions/${encodeURIComponent(sessionId)}`, {
            method: 'DELETE'
        });
        if (!response.ok) {
            throw new Error(await extractErrorMessage(response));
        }
        await loadHistory();
    } catch (err) {
        showError(`Failed to delete session: ${err.message}`);
        button.disabled = false;
    }
}

async function loadHistory() {
    historyStatus.classList.add('hidden');
    historyStatus.textContent = '';

    try {
        const response = await apiFetch('/api/interviews/sessions');
        if (!response.ok) {
            throw new Error(await extractErrorMessage(response));
        }
        const sessions = await response.json();
        historyList.innerHTML = '';

        if (!Array.isArray(sessions) || sessions.length === 0) {
            const empty = document.createElement('li');
            empty.className = 'text-sm text-slate-500 py-4 text-center border border-dashed border-slate-200 rounded-xl';
            empty.textContent = 'No completed sessions yet.';
            historyList.appendChild(empty);
            return;
        }

        sessions.forEach((item) => {
            const li = document.createElement('li');
            li.className = 'p-3.5 rounded-xl border border-slate-200 bg-slate-50 space-y-2';

            const topRow = document.createElement('div');
            topRow.className = 'flex items-start justify-between gap-2';

            const roleTitle = document.createElement('p');
            roleTitle.className = 'font-semibold text-sm text-slate-900';
            roleTitle.textContent = item.jobTitle;

            const scoreBadge = document.createElement('span');
            scoreBadge.className = 'shrink-0 text-xs font-bold px-2 py-0.5 rounded-full bg-indigo-100 text-indigo-800';
            scoreBadge.textContent = `${item.overallScore ?? 0}/100`;

            topRow.append(roleTitle, scoreBadge);

            const meta = document.createElement('p');
            meta.className = 'text-xs text-slate-500';
            const dateStr = item.createdAt ? new Date(item.createdAt).toLocaleString() : '';
            meta.textContent = `${item.interviewType} • ${dateStr}`;

            const actions = document.createElement('div');
            actions.className = 'flex items-center gap-2 pt-1';

            const viewBtn = document.createElement('button');
            viewBtn.type = 'button';
            viewBtn.className = 'px-2.5 py-1 rounded-md text-xs font-semibold bg-white border border-slate-300 text-slate-700 hover:bg-slate-100';
            viewBtn.textContent = 'View Details';
            viewBtn.addEventListener('click', () => loadSessionDetail(item.id));

            const delBtn = document.createElement('button');
            delBtn.type = 'button';
            delBtn.className = 'px-2.5 py-1 rounded-md text-xs font-semibold text-red-700 hover:bg-red-50';
            delBtn.textContent = 'Delete';
            delBtn.addEventListener('click', () => deleteSession(item.id, delBtn));

            actions.append(viewBtn, delBtn);
            li.append(topRow, meta, actions);
            historyList.appendChild(li);
        });
    } catch (err) {
        historyStatus.textContent = `Could not load history: ${err.message}`;
        historyStatus.classList.remove('hidden');
    }
}

setupForm.addEventListener('submit', async (event) => {
    event.preventDefault();
    showError(null);

    const jobTitle = jobTitleInput.value.trim();
    const interviewType = interviewTypeSelect.value;

    if (!jobTitle) {
        showError('Please enter a job title.');
        return;
    }

    generateQuestionsBtn.disabled = true;
    generateQuestionsBtn.textContent = 'Generating Questions...';

    try {
        const response = await apiFetch('/api/interviews/questions', {
            method: 'POST',
            headers: { 'Content-Type': 'application/json' },
            body: JSON.stringify({ jobTitle, interviewType })
        });
        if (!response.ok) {
            throw new Error(await extractErrorMessage(response));
        }
        const data = await response.json();
        renderQuestionsForm(data);
    } catch (err) {
        showError(`Failed to generate questions: ${err.message}`);
    } finally {
        generateQuestionsBtn.disabled = false;
        generateQuestionsBtn.textContent = 'Generate 5 Questions';
    }
});

answersForm.addEventListener('submit', async (event) => {
    event.preventDefault();
    showError(null);

    if (!currentInterview || !Array.isArray(currentInterview.questions) || currentInterview.questions.length !== 5) {
        showError('Please generate 5 interview questions first.');
        return;
    }

    const answers = [];
    for (let i = 0; i < 5; i += 1) {
        const textarea = document.getElementById(`answer-${i}`);
        const value = textarea ? textarea.value.trim() : '';
        if (!value) {
            showError(`Please enter an answer for Question ${i + 1}.`);
            if (textarea) {
                textarea.focus();
            }
            return;
        }
        answers.push(value);
    }

    submitAnswersBtn.disabled = true;
    submitAnswersBtn.textContent = 'Evaluating & Saving...';

    try {
        const response = await apiFetch('/api/interviews/sessions', {
            method: 'POST',
            headers: { 'Content-Type': 'application/json' },
            body: JSON.stringify({
                jobTitle: currentInterview.jobTitle,
                interviewType: currentInterview.interviewType,
                questions: currentInterview.questions,
                answers
            })
        });
        if (!response.ok) {
            throw new Error(await extractErrorMessage(response));
        }
        const savedSession = await response.json();
        renderSessionDetails(savedSession, 'Saved Coaching Evaluation');
        await loadHistory();
    } catch (err) {
        showError(`Failed to evaluate and save interview: ${err.message}`);
    } finally {
        submitAnswersBtn.disabled = false;
        submitAnswersBtn.textContent = 'Submit Answers & Save Coaching Session';
    }
});

refreshHistoryBtn.addEventListener('click', () => loadHistory());

document.addEventListener('DOMContentLoaded', async () => {
    await initAuthenticatedNav();
    await loadHistory();
});
