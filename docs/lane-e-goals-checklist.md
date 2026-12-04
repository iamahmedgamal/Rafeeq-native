# Lane E — goals (أهدافك) checklist

Source of truth: `src/components/Goals.jsx` (legacy 2.10.53). Storage key `rafeeq_life_goals_v1`.
Native: `eg.rafeeq.app.goals.GoalsStore` (pure logic, parity-tested) + `eg.rafeeq.app.goals.ui.GoalsScreen`, entry `GoalsLane`.

## Behaviour (all in GoalsStore)
- [x] read: broken JSON reads as an empty list
- [x] add: blank title ignored; trimmed, max 100 chars; new goal prepended; id `goal_<ms>`
- [x] toggle: flips done, stamps completedAt when done, clears it when undone
- [x] remove by id
- [x] stats: done, active = total - done, progress = round(done/total*100), earned milestones
- [x] filter all / active / done
- [x] active line: «فاضلك N هدف/أهداف على قائمتك» / «كل أهدافك الحالية خلصت — برافو عليك»
- [x] milestones: 1 أول خطوة، 3 ماشي بثبات، 5 صاحب إنجاز، 10 خطوات كبيرة
- [x] categories: شخصي، الأسرة، المستندات، التعليم، الشغل، الصحة
- [x] parity tests: 4 (stats incl. 67% rounding case, filters, add/toggle/remove, storage round-trip + garbage). Mutation-checked: floor progress and inverted active filter both fail the gate.

## Strings (verbatim)
Header: رحلتك خطوة بخطوة · أهدافك وإنجازاتك · حوّل اللي في بالك لخطوات صغيرة تقدر تتابعها وتحتفل بإنجازها. · هدف تم إنجازه · نسبة التقدم · لسه ما حددتش أهداف. ابدأ بهدف واحد صغير تحت، وكل خطوة هتفرق.
Form: ضيف هدف جديد · مثلاً: أخلص ورق تجديد الرخصة · الموعد المستهدف · إضافة الهدف.
List: قائمة أهدافك · الكل · لسه · اتعملت · · الموعد {dmy} · مفيش أهداف في الفلتر ده · لسه مفيش أهداف · ابدأ بهدف صغير، وكل خطوة هتفرق. · حذف الهدف.
Milestones: إنجازاتك · البيانات دي محفوظة على جهازك فقط، ومش بتظهر في لوحة الإدارة.
Screen title: أهدافك (App.jsx:1326).

## Not done / device-only
- [x] «اكتب أول هدف» button in the empty state (FocusRequester on the title field, legacy DOM query not needed)
- [ ] Due date uses a masked dd/mm/yyyy text field, not the legacy native DateInput picker
- [ ] Not rendered yet by Paparazzi (light/dark) — not a closed screen until it is. Local verticalScroll wrapper dropped in r26; ScreenScaffold scrolls.
