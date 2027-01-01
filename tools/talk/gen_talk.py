#!/usr/bin/env python3
"""Writes everybody's words: tools/talk/*.talk -> data/noirm/people/<id>.json and the talk.noirm.* lines of the three languages.

A .talk file:
    key = value            head: tone, pitch, speed, seal, edge, like (a,b), words / field / gift (perk=0.1, ...), minutes,
                           day (0 train, 4000 read, ...), holds (read=item, ...), method (json), pupil (Name | look | tone; once per pupil)
    [topic]                from here on: lines on this topic, one each
    (if, !not) {gesture} English :: Spanish          both brackets are optional; %s in most lines is the player's name
    ? (if) {gesture} English :: Spanish              a question of theirs (under any topic); its answers follow
      > +2 flag=value | English :: Spanish => what they say to it :: in Spanish
    [quiz]                 questions of a lesson: first answer right, last part why
    English :: Spanish | right :: bien | wrong :: mal | wrong :: mal | why :: por que
ui.txt holds the other lines: key = English :: Spanish  (key without talk.noirm.)
Run: python3 tools/talk/gen_talk.py [check]
"""
import json, re, sys
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
HERE = Path(__file__).resolve().parent
OUT = ROOT / 'src/main/resources/data/noirm/people'
LANG = ROOT / 'src/main/resources/assets/noirm/lang'
GESTURES = set('nod shake point cross bow thumb shrug scratch think open fist wave laugh hips shoulder help slump'.split())


def two(text, where):
    parts = text.split('::')
    if len(parts) != 2:
        raise SystemExit(f'{where}: needs "English :: Spanish": {text[:80]}')
    return parts[0].strip(), parts[1].strip()


def front(text, where):
    """(if, if) {gesture} rest"""
    when, do = [], ''
    m = re.match(r'\(([^)]*)\)\s*', text)
    if m and re.fullmatch(r'[!a-z0-9_:=., |-]*', m.group(1)):
        when = [w.strip() for w in m.group(1).split(',') if w.strip()]
        text = text[m.end():]
    m = re.match(r'\{([a-z]+)\}\s*', text)
    if m:
        do = m.group(1)
        if do not in GESTURES:
            raise SystemExit(f'{where}: no gesture {do}')
        text = text[m.end():]
    return when, do, text


def read(path):
    who, words = path.stem, {}
    d, topics, asks, pupils, topic, count, quiz = {}, {}, [], [], None, {}, 0
    for n, raw in enumerate(path.read_text(encoding='utf-8').splitlines(), 1):
        line, where = raw.strip(), f'{path.name}:{n}'
        if not line or line.startswith('#'):
            continue
        m = re.fullmatch(r'\[([a-z0-9_.:]+)\]', line)
        if m:
            topic = m.group(1)
            continue
        if topic is None:
            k, v = (x.strip() for x in line.split('=', 1))
            if k in ('pitch', 'speed'):
                d[k] = float(v)
            elif k == 'minutes':
                d[k] = int(v)
            elif k == 'like':
                d[k] = [x.strip() for x in v.split(',')]
            elif k in ('words', 'field', 'gift'):
                d[k] = {a.split('=')[0].strip(): float(a.split('=')[1]) for a in v.split(',')}
            elif k == 'holds':
                d[k] = {a.split('=')[0].strip(): a.split('=')[1].strip() for a in v.split(',')}
            elif k == 'day':
                d[k] = [{'from': int(a.split()[0]), 'do': a.split()[1]} for a in v.split(',')]
            elif k == 'method':
                d[k] = json.loads(v)
            elif k == 'pupil':
                p = [x.strip() for x in v.split('|')]
                pupils.append({'name': p[0], 'look': p[1], 'tone': p[2] if len(p) > 2 else 'pupil'})
            else:
                d[k] = v
            continue
        if topic == 'quiz':
            quiz += 1
            parts = [two(x, where) for x in line.split('|')]
            if len(parts) != 5:
                raise SystemExit(f'{where}: a question needs three answers and a why')
            for suffix, text in zip(('', '.a1', '.a2', '.a3', '.why'), parts):
                words[f'{who}.quiz.{quiz}{suffix}'] = text
            continue
        if line.startswith('>'):
            left, right = line[1:].split('=>')
            head, said = left.split('|', 1)
            a = asks[-1]
            r = {'id': str(len(a['answers']) + 1)}
            for part in head.split():
                if '=' in part:
                    r['set'] = part
                else:
                    r['bond'] = float(part)
            a['answers'].append(r)
            words[f"{who}.{a['id']}.{r['id']}"] = two(said, where)
            words[f"{who}.{a['id']}.{r['id']}.re"] = two(right, where)
            continue
        ask = line.startswith('?')
        when, do, text = front(line.lstrip('? ').strip(), where)
        name = 'ask' if ask else topic.replace(':', '_')
        count[name] = count.get(name, 0) + 1
        o = {'id': f'{name}.{count[name]}'}
        if when:
            o['if'] = when
        if do:
            o['do'] = do
        words[f"{who}.{o['id']}"] = two(text, where)
        if ask:
            asks.append(o | {'answers': []})
        else:
            topics.setdefault(topic, []).append(o)
    d['topics'] = topics
    if asks:
        d['asks'] = asks
    if pupils:
        d['pupils'] = pupils
    if quiz:
        d.setdefault('method', {})['quiz'] = quiz
    return who, d, words


def main():
    check = 'check' in sys.argv
    words, people = {}, {}
    for path in sorted(HERE.glob('*.talk')):
        who, d, w = read(path)
        people[who] = d
        words |= w
    for n, raw in enumerate((HERE / 'ui.txt').read_text(encoding='utf-8').splitlines(), 1):
        if raw.strip() and not raw.startswith('#'):
            k, v = raw.split(' = ', 1)
            words[k.strip()] = two(v, f'ui.txt:{n}')
    for k, (en, es) in words.items():
        if sorted(re.findall(r'%(?:\d\$)?s', en)) != sorted(re.findall(r'%(?:\d\$)?s', es)):
            print('warning: not the same %s in', k)
        if re.search(r'%(?!(\d\$)?s)', (en + es).replace('%%', '')):
            raise SystemExit(f'{k}: a lone %: {en} {es}')
    for p in people.values():
        for like in p.get('like', []):
            if like not in people:
                raise SystemExit(f'nobody is called {like}')
    files = {OUT / f'{who}.json': json.dumps(d, ensure_ascii=False, indent=1) + '\n' for who, d in people.items()}
    for i, lang in ((0, 'en_us'), (1, 'es_es'), (1, 'es_mx')):
        path = LANG / f'{lang}.json'
        old = json.loads(path.read_text(encoding='utf-8'))
        new = {k: v for k, v in old.items() if not k.startswith('talk.noirm.')}
        new |= {f'talk.noirm.{k}': v[i] for k, v in words.items()}
        files[path] = json.dumps(new, ensure_ascii=False, indent=2) + '\n'
    stale = [p for p, text in files.items() if not p.exists() or p.read_text(encoding='utf-8') != text] + [p for p in OUT.glob('*.json') if p not in files]
    if check:
        if stale:
            raise SystemExit('run python3 tools/talk/gen_talk.py: ' + ', '.join(p.name for p in stale))
    else:
        OUT.mkdir(parents=True, exist_ok=True)
        for p in OUT.glob('*.json'):
            if p not in files:
                p.unlink()
        for p, text in files.items():
            p.write_text(text, encoding='utf-8')
    lines = sum(len(v) for p in people.values() for v in p['topics'].values())
    print(f'{len(people)} people, {lines} lines, {len(words)} texts')


if __name__ == '__main__':
    main()
