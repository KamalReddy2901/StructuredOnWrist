import { readFileSync, writeFileSync, unlinkSync } from 'node:fs';
import { homedir } from 'node:os';
import { join } from 'node:path';

export const timezone = process.env.STRUCTURED_TIMEZONE ?? 'Asia/Kolkata';

function dayFrom(offset) {
  const format = new Intl.DateTimeFormat('sv-SE', { timeZone: timezone, dateStyle: 'short' });
  const today = Date.parse(format.format(new Date()) + 'T00:00:00Z');
  return new Date(today + offset * 86400000).toISOString().slice(0, 10);
}

export async function call(client, name, args = {}) {
  const started = performance.now();
  let result;
  try {
    result = await client.callTool({ name, arguments: args }, { timeout: 15000 });
  } catch (error) {
    const code = Number.isInteger(error.code) ? ` (code ${error.code})` : '';
    throw new Error(`${name}: MCP call failed${code}`);
  }
  if (result.isError || !result.structuredContent) {
    throw new Error(`${name}: server returned an error or omitted structuredContent`);
  }
  const textContent = result.content.filter(item => item.type === 'text');
  const encodings = textContent.map(item => {
    try {
      JSON.parse(item.text);
      return 'JSON text';
    } catch {
      return 'plain text';
    }
  });
  return {
    data: result.structuredContent,
    ms: Math.round(performance.now() - started),
    contentTypes: result.content.map(item => item.type),
    textEncodings: encodings
  };
}

function stringFormat(value) {
  if (/^[a-f0-9]{8}(-[a-f0-9]{4}){3}-[a-f0-9]{12}$/i.test(value)) return '<UUID>';
  if (/^\d{4}-\d{2}-\d{2}$/.test(value)) return '<YYYY-MM-DD>';
  if (/^\d{4}-\d{2}-\d{2}T/.test(value)) {
    if (value.endsWith('Z')) return '<ISO 8601 UTC>';
    return /[+-]\d\d:\d\d$/.test(value) ? '<ISO 8601 with offset>' : '<ISO 8601 local>';
  }
  if (/^#[0-9a-f]{3,8}$/i.test(value)) return `<hex color #${'X'.repeat(value.length - 1)}>`;
  return '<redacted>';
}

function redactTask(task, tool) {
  const fields = tool.outputSchema?.properties?.tasks?.items?.properties ?? {};
  return Object.fromEntries(Object.entries(task).filter(([key]) => Object.hasOwn(fields, key)).map(([key, value]) => {
    if (value === null) return [key, null];
    if (key === 'subtasks') {
      return [key, value.slice(0, 1).map(subtask => ({
        id: stringFormat(subtask.id), title: '<redacted>',
        completed_at: subtask.completed_at ? stringFormat(subtask.completed_at) : null
      }))];
    }
    if (typeof value === 'string') {
      if (['title', 'note'].includes(key)) return [key, '<redacted>'];
      if (key === 'symbol') return [key, '<Structured symbol code>'];
      if (key === 'timezone') return [key, '<timezone string>'];
      return [key, stringFormat(value)];
    }
    if (typeof value === 'number') return [key, Number.isInteger(value) ? '<integer>' : '<decimal>'];
    if (typeof value === 'boolean') return [key, '<boolean>'];
    if (Array.isArray(value)) return [key, value.length ? ['<redacted entry>'] : []];
    return [key, '<redacted object>'];
  }));
}

export async function readSchedule(client, tools) {
  const range = { day_from: dayFrom(0), day_to: dayFrom(6), timezone, limit: 200 };
  const requests = [
    ['today', 'get_today', { timezone }],
    ['tomorrow', 'get_tasks_for_day', { timezone, day: dayFrom(1) }],
    ['sevenDays', 'list_tasks', range],
    ['nextSevenDays', 'list_tasks', { ...range, day_from: dayFrom(1), day_to: dayFrom(7) }],
    ['historical', 'list_tasks', { ...range, day_from: dayFrom(-7), day_to: dayFrom(-1) }],
    ['inbox', 'get_inbox', {}],
    ['imported', 'list_tasks', { ...range, is_imported: true }],
    ['limitCheck', 'list_tasks', { ...range, limit: 1 }]
  ];
  const results = {};
  const todayIds = new Set();
  const observed = new Set();
  const samples = {};
  for (const [label, name, args] of requests) {
    try {
      const { data, ...measurement } = await call(client, name, args);
      const tool = tools.find(tool => tool.name === name);
      const tasks = data.tasks;
      for (const task of tasks) {
        if (task.is_recurring) observed.add('recurring task');
        if (task.is_recurring && task.recurring_id) observed.add('recurring series ID');
        if (task.is_recurring && task.id === null) observed.add('recurring occurrence with null task ID');
        if (task.is_all_day) observed.add('all-day task');
        if (task.external_calendar_id) observed.add('imported task');
        if (task.completed_at) observed.add('completion timestamp');
        if (task.note) observed.add('nonempty note');
        if (task.subtasks?.length) observed.add('nested subtasks');
        if (task.alerts?.length) observed.add('nonempty reminders');
        if (task.timezone) observed.add('non-null task timezone');
        if (typeof task.start_time === 'number') observed.add('numeric start time');
        if (typeof task.start_time === 'number' && !Number.isInteger(task.start_time)) {
          observed.add('fractional start time');
        }
        if (task.color) observed.add(/^#/.test(task.color) ? 'hex task color' : 'named task color');
        if (task.symbol) observed.add('icon symbol code');
        if (label === 'today' && task.id) todayIds.add(task.id);
        if (label === 'sevenDays' && todayIds.has(task.id)) observed.add('matching task ID across day and range views');
      }
      const sample = tasks.find(task => task.is_recurring && task.recurring_id)
        ?? tasks.find(task => task.id && task.subtasks?.length) ?? tasks[0];
      if (sample && ['today', 'inbox', 'sevenDays'].includes(label)) samples[label] = redactTask(sample, tool);
      results[label] = {
        ...measurement,
        fields: Object.keys(data),
        returnedTasks: tasks.length === 0 ? 'empty' : 'nonempty',
        truncated: data.truncated,
        expandedRequestedRange: data.recurring_range
          ? data.recurring_range.day_from === args.day_from && data.recurring_range.day_to === args.day_to
          : undefined,
        echoedDateAndZone: data.day ? data.day === (args.day ?? dayFrom(0)) && data.timezone === timezone : undefined
      };
    } catch (error) {
      results[label] = { error: error.message.split(':')[0] + ': request or validation failed' };
    }
  }
  return { results, observed: [...observed].sort(), samples };
}

const disposable = '[DISPOSABLE] Structured on Wrist Phase 0';
const renamed = disposable + ' · Renamed';
const checkpoint = join(homedir(), 'Library', 'Caches', 'structured-on-wrist-phase-0-task.json');

function loadCheckpoint() {
  try {
    return JSON.parse(readFileSync(checkpoint, 'utf8'));
  } catch (error) {
    if (error.code === 'ENOENT') return null;
    throw new Error('Could not read the disposable task checkpoint.');
  }
}

function verify(valid, stage) {
  if (!valid) throw new Error(`Could not verify disposable task ${stage}.`);
}

export async function writeExperiment(client, remove) {
  const stored = loadCheckpoint();
  if (remove) {
    if (!stored?.id) throw new Error('No confirmed disposable task ID is available for cleanup.');
    const range = { day_from: stored.day, day_to: stored.day, title_contains: disposable, limit: 200 };
    if (!stored.deleted) {
      const { data } = await call(client, 'delete_task', { id: stored.id, confirmation_title: renamed });
      verify(data.deletion?.id === stored.id && data.deletion?.status === 'deleted', 'deletion');
      writeFileSync(checkpoint, JSON.stringify({ ...stored, deleted: true }), { mode: 0o600 });
    }
    const read = await call(client, 'list_tasks', { ...range, timezone });
    verify(!read.data.tasks.some(task => task.id === stored.id) && !read.data.truncated, 'absence after deletion');
    unlinkSync(checkpoint);
    return { deleted: true, absentFromFreshTimeline: true };
  }

  if (stored) throw new Error('A previous create attempt is recorded; inspect it before any further creation.');
  const account = (await call(client, 'get_account')).data;
  const { data: symbols } = await call(client, 'get_supported_symbols', { category: 'Office' });
  const symbol = symbols.symbols.find(item => item.code === 'checkmark')?.code ?? symbols.symbols[0]?.code;
  const color = account.color_palette.find(value => value !== account.default_color) ?? 'nature';
  verify(symbol, 'assignable icon lookup');
  const day = dayFrom(0);
  const initialDay = dayFrom(1);
  writeFileSync(checkpoint, JSON.stringify({ day, initialDay, pending: true }), { mode: 0o600, flag: 'wx' });
  const { data: created } = await call(client, 'create_task', {
    title: disposable, symbol, day: initialDay, start_time: 19, timezone, duration: 15, alerts: [{ type: 'none' }]
  });
  const id = created.task?.id;
  verify(id && created.task.title === disposable && !created.task.sharing, 'creation');
  writeFileSync(checkpoint, JSON.stringify({ id, day, initialDay }), { mode: 0o600 });
  console.log('Verified disposable task creation.');

  const { data: changed } = await call(client, 'update_task', {
    id, title: renamed, day, start_time: 20, timezone, duration: 25, color
  });
  const edited = changed.task;
  verify(edited?.id === id && edited.title === renamed && edited.day === day &&
    edited.start_time === 20 && edited.duration === 25 && edited.color !== created.task.color, 'edits');
  console.log('Verified rename, reschedule, duration, and color.');

  const { data: done } = await call(client, 'complete_task', { id });
  verify(done.completion?.id === id && done.completion?.status === 'completed' && done.completion?.completed_at,
    'completion');
  const { data: reopened } = await call(client, 'update_task', { id, is_completed: false });
  verify(reopened.task?.id === id && reopened.task.completed_at === null, 'reopening');
  console.log('Verified completion and reopening.');

  const subtaskTitle = 'Phase 0 disposable subtask';
  const { data: subtasks } = await call(client, 'edit_subtasks', {
    id, operations: [{ op: 'add', title: subtaskTitle }]
  });
  verify(subtasks.task?.id === id && subtasks.task.subtasks.some(item => item.title === subtaskTitle && item.id),
    'subtask addition');
  const { data: reminders } = await call(client, 'update_task', {
    id, alerts: [{ type: 'start' }], alert_sound: 'none'
  });
  verify(reminders.task?.id === id && reminders.task.alerts.some(alert => alert.type === 'start') &&
    reminders.task.alert_sound === 'none', 'silent reminder configuration');

  const { data: read } = await call(client, 'list_tasks', {
    day_from: day, day_to: day, timezone, title_contains: disposable, limit: 200
  });
  verify(read.tasks.some(task => task.id === id && task.title === renamed && task.duration === 25 &&
    task.completed_at === null && task.subtasks.some(item => item.title === subtaskTitle)), 'read-back');
  return { title: renamed, day, localStartTime: '20:00', durationMinutes: 25,
    subtaskAdded: true, silentStartReminderConfigured: true, verifiedInFreshRead: true, awaitingAppCheck: true };
}
