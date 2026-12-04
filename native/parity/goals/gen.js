// Parity fixture for eg.rafeeq.app.goals.GoalsStore.
// The goals logic lives inline in src/components/Goals.jsx (no util module), so this script
// re-derives each expected value from the component's own expressions (lines 24-37, 50) and
// writes them out. Regenerate: node native/parity/goals/gen.js
const fs = require('fs')
const path = require('path')

const milestones = [
  { count: 1, title: 'أول خطوة', detail: 'أنجزت أول هدف ليك' },
  { count: 3, title: 'ماشي بثبات', detail: 'أنجزت 3 أهداف' },
  { count: 5, title: 'صاحب إنجاز', detail: 'أنجزت 5 أهداف' },
  { count: 10, title: 'خطوات كبيرة', detail: 'أنجزت 10 أهداف' }
]

// Goals.jsx:24-27, 50
const stats = items => {
  const done = items.filter(x => x.done).length
  const active = items.length - done
  const progress = items.length ? Math.round(done / items.length * 100) : 0
  const earned = milestones.filter(x => done >= x.count).map(x => x.count)
  const line = active > 0 ? `فاضلك ${active} ${active === 1 ? 'هدف' : 'أهداف'} على قائمتك` : 'كل أهدافك الحالية خلصت — برافو عليك'
  return { done, active, progress, earned, line }
}
// Goals.jsx:28
const visible = (items, filter) => items.filter(x => filter === 'all' || (filter === 'done' ? x.done : !x.done))
// Goals.jsx:30-37
const add = (items, title, category, due, now) => title.trim()
  ? [{ id: `goal_${now}`, title: title.trim(), category, due, done: false, createdAt: now }, ...items]
  : items
const toggle = (items, id, now) => items.map(x => x.id === id ? { ...x, done: !x.done, completedAt: !x.done ? now : null } : x)
const remove = (items, id) => items.filter(x => x.id !== id)

const g = (id, title, category, due, done, createdAt, completedAt = null) => ({ id, title, category, due, done, createdAt, completedAt })

const lists = {
  empty: [],
  one: [g('goal_1', 'أخلص ورق الرخصة', 'المستندات', '2026-12-20', false, 1)],
  mixed: [
    g('goal_1', 'أخلص ورق الرخصة', 'المستندات', '2026-12-20', true, 1, 2),
    g('goal_2', 'أجمع مقدم الشقة', 'شخصي', '', false, 3),
    g('goal_3', 'أتعلم إنجليزي', 'التعليم', '2027-01-10', false, 4),
    g('goal_4', 'أمشي 3 مرات في الأسبوع', 'الصحة', '', true, 5, 6)
  ],
  thirds: [g('goal_1', 'أ', 'شخصي', '', true, 1, 2), g('goal_2', 'ب', 'شخصي', '', false, 3), g('goal_3', 'ج', 'شخصي', '', false, 4)],
  twoThirds: [g('goal_1', 'أ', 'شخصي', '', true, 1, 2), g('goal_2', 'ب', 'شخصي', '', true, 3, 4), g('goal_3', 'ج', 'شخصي', '', false, 5)],
  allDone: [g('goal_1', 'أ', 'شخصي', '', true, 1, 2), g('goal_2', 'ب', 'الأسرة', '', true, 3, 4)]
}

const out = {
  stats: Object.entries(lists).map(([name, items]) => ({ name, items, expected: stats(items) })),
  visible: Object.entries(lists).flatMap(([name, items]) =>
    ['all', 'active', 'done'].map(f => ({ name, filter: f, items, ids: visible(items, f).map(x => x.id) }))),
  mutations: [
    { name: 'add-blank', input: lists.mixed, expected: add(lists.mixed, '   ', 'شخصي', '', 99) },
    { name: 'add-new', input: lists.mixed, expected: add(lists.mixed, '  هدف جديد  ', 'الشغل', '2027-02-01', 99) },
    { name: 'toggle-done', input: lists.mixed, expected: toggle(lists.mixed, 'goal_2', 77) },
    { name: 'toggle-undone', input: lists.mixed, expected: toggle(lists.mixed, 'goal_1', 77) },
    { name: 'toggle-missing', input: lists.mixed, expected: toggle(lists.mixed, 'nope', 77) },
    { name: 'remove', input: lists.mixed, expected: remove(lists.mixed, 'goal_3') }
  ]
}

const dest = path.join(__dirname, '..', '..', '..', 'app', 'src', 'test', 'resources', 'goals', 'cases.json')
fs.mkdirSync(path.dirname(dest), { recursive: true })
fs.writeFileSync(dest, JSON.stringify(out, null, 1))
console.log('wrote', dest, 'stats', out.stats.length, 'visible', out.visible.length, 'mutations', out.mutations.length)
