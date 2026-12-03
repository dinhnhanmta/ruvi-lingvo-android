"""Offline Russian lemmatization and inflection tables."""

import re

RUSSIAN_WORD = re.compile(r'[а-яё]+(?:-[а-яё]+)*')
MORPH = None


def _parses(word):
    if len(word) > 80 or not RUSSIAN_WORD.fullmatch(word):
        return []
    global MORPH
    if MORPH is None:
        from pymorphy3 import MorphAnalyzer
        from pymorphy3_dicts_ru import get_path
        MORPH = MorphAnalyzer(path=get_path(), lang='ru')
    return MORPH.parse(word)


def lemmas(word):
    return list(dict.fromkeys(parse.normal_form for parse in _parses(word)))


PARTS_OF_SPEECH = {
    'INFN': 'Động từ', 'VERB': 'Động từ', 'NOUN': 'Danh từ',
    'ADJF': 'Tính từ', 'ADJS': 'Tính từ', 'NPRO': 'Đại từ', 'NUMR': 'Số từ',
}
CASES = {
    'nomn': 'Cách 1', 'gent': 'Cách 2', 'gen1': 'Cách 2', 'gen2': 'Cách 2 (bộ phận)',
    'datv': 'Cách 3', 'accs': 'Cách 4', 'acc2': 'Cách 4 (biến thể)', 'ablt': 'Cách 5',
    'loct': 'Cách 6', 'loc1': 'Cách 6', 'loc2': 'Cách 6 (chỉ nơi chốn)', 'voct': 'Hô cách',
}
TENSES = {'pres': 'Hiện tại', 'past': 'Quá khứ', 'futr': 'Tương lai'}
GENDERS = {'masc': 'Giống đực', 'femn': 'Giống cái', 'neut': 'Giống trung'}
NUMBERS = {'sing': 'Số ít', 'plur': 'Số nhiều'}
PERSONS = {'1per': 'Ngôi 1', '2per': 'Ngôi 2', '3per': 'Ngôi 3'}
VOICES = {'actv': 'chủ động', 'pssv': 'bị động'}
ANIMACY = {'anim': 'hữu sinh', 'inan': 'vô sinh'}
FUTURE_AUXILIARIES = {
    ('1per', 'sing'): 'буду', ('1per', 'plur'): 'будем',
    ('2per', 'sing'): 'будешь', ('2per', 'plur'): 'будете',
    ('3per', 'sing'): 'будет', ('3per', 'plur'): 'будут',
}
VERB_SECTIONS = ('Nguyên mẫu', 'Hiện tại', 'Quá khứ', 'Tương lai', 'Mệnh lệnh')


def word_forms(word):
    """Return each known lemma with its labeled forms. Lookup also accepts guesses."""
    paradigms = {}
    seen = set()
    for parse in _parses(word):
        if not parse.is_known:
            continue
        root = parse.normalized
        part = PARTS_OF_SPEECH.get(root.tag.POS)
        if part is None:
            continue
        lexeme = parse.lexeme
        signature = tuple((form.word, str(form.tag)) for form in lexeme)
        if signature in seen:
            continue
        seen.add(signature)
        aspect = {'impf': 'chưa hoàn thành', 'perf': 'hoàn thành'}.get(root.tag.aspect)
        if aspect:
            part = f'{part} {aspect}'
        sections = paradigms.setdefault((root.word, part), {})
        compound_future = {}
        for form in lexeme:
            section, detail = _form_labels(form.tag)
            row = (form.word, detail)
            sections.setdefault(section, {})[row] = None
            if root.tag.aspect == 'impf' and section == 'Hiện tại':
                auxiliary = FUTURE_AUXILIARIES.get((form.tag.person, form.tag.number))
                if auxiliary:
                    compound_future[(f'{auxiliary} {root.word}', detail)] = None
        if compound_future and 'Tương lai' not in sections:
            sections['Tương lai'] = compound_future
    return [(lemma, part, [(section, list(rows)) for section, rows in _ordered_sections(sections)])
            for (lemma, part), sections in paradigms.items()]


def _ordered_sections(sections):
    ordered = {section: sections[section] for section in VERB_SECTIONS if section in sections}
    ordered.update(sections)
    return ordered.items()


def _form_labels(tag):
    number = NUMBERS.get(tag.number, '')
    gender = GENDERS.get(tag.gender, '') if tag.POS != 'NOUN' else ''
    tense = TENSES.get(tag.tense, '')
    case = CASES.get(tag.case, '')
    if tag.POS == 'INFN':
        return 'Nguyên mẫu', ''
    if tag.POS == 'VERB':
        if tag.mood == 'impr':
            return 'Mệnh lệnh', number
        person = PERSONS.get(tag.person)
        if person:
            return tense or 'Dạng đã chia', f'{person} {number.lower()}'.strip()
        return tense or 'Dạng đã chia', gender or number
    if tag.POS == 'GRND':
        return 'Trạng động từ', tense
    if tag.POS in ('PRTF', 'PRTS'):
        kind = 'Phân từ ngắn' if tag.POS == 'PRTS' else 'Phân từ'
        label = ' '.join(filter(None, (kind, VOICES.get(tag.voice), tense.lower())))
    elif tag.POS == 'ADJS':
        label = 'Dạng ngắn'
    elif tag.POS == 'COMP':
        return 'So sánh hơn', ''
    else:
        label = number or 'Các dạng'
    animacy = ANIMACY.get(tag.animacy) if tag.case == 'accs' and tag.POS in ('ADJF', 'PRTF') else None
    detail = ' · '.join(filter(None, (case, gender or (number if label != number else ''), animacy)))
    return label, detail
