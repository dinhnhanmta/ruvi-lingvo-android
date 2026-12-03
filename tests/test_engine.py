import tempfile
import unittest
from pathlib import Path

from ruvi_engine import LsdError, lemmas, unpack_lsd, word_forms
from lingvoreader.bitstream import BitStream
from lingvoreader.lentable import LenTable

FIXTURES = Path(__file__).parent / 'fixtures'


class EngineTest(unittest.TestCase):
    def test_huffman_prefixes_respect_section_boundaries(self):
        lengths = [*range(1, 10), 9]
        fields = f'{len(lengths):032b}{4:08b}' + ''.join(
            f'{index:04b}{length:04b}' for index, length in enumerate(lengths))
        table = int(fields, 2).to_bytes(len(fields) // 8, 'big')
        # Codes 0, 111111111, 10, and four more zeros fill two bytes.
        encoded = int('0111111111100000', 2).to_bytes(2, 'big')
        stream = BitStream(table + encoded + b'\xff\x00')
        decoder = LenTable(stream)
        stream.seek(len(table), len(table) + len(encoded))
        self.assertEqual([0, 9, 1, 0, 0, 0, 0], [decoder.decode() for _ in range(7)])
        self.assertEqual(stream.end, stream.position)
        stream.seek(len(table) + len(encoded), len(table) + len(encoded) + 1)
        with self.assertRaises(LsdError):
            decoder.decode()

    def test_inflected_lookup_and_ambiguity(self):
        self.assertIn('читать', lemmas('читаю'))
        self.assertIn('человек', lemmas('людей'))
        self.assertTrue({'идти', 'слать'}.issubset(lemmas('шли')))
        self.assertIn('берёза', lemmas('берёзы'))
        self.assertEqual([], lemmas('đi bộ'))

    def test_conjugation_from_an_inflected_verb(self):
        lemma, part, groups = word_forms('играю')[0]
        self.assertEqual(('играть', 'Động từ chưa hoàn thành'), (lemma, part))
        groups = dict(groups)
        self.assertIn(('играешь', 'Ngôi 2 số ít'), groups['Hiện tại'])
        self.assertIn(('играли', 'Số nhiều'), groups['Quá khứ'])
        self.assertIn(('играй', 'Số ít'), groups['Mệnh lệnh'])
        self.assertIn(('буду играть', 'Ngôi 1 số ít'), groups['Tương lai'])
        self.assertIn(('прочитаю', 'Ngôi 1 số ít'), dict(word_forms('прочитать')[0][2])['Tương lai'])
        self.assertIn(('буду', 'Ngôi 1 số ít'), dict(word_forms('быть')[0][2])['Tương lai'])

    def test_declension_and_multiple_lemmas(self):
        lemma, part, groups = word_forms('книгой')[0]
        self.assertEqual(('книга', 'Danh từ'), (lemma, part))
        self.assertIn(('книгой', 'Cách 5'), dict(groups)['Số ít'])
        self.assertIn(('книг', 'Cách 2'), dict(groups)['Số nhiều'])
        adjective = next(groups for lemma, _, groups in word_forms('новые') if lemma == 'новый')
        self.assertIn(('новый', 'Cách 1 · Giống đực'), dict(adjective)['Số ít'])
        self.assertEqual({'идти', 'слать'}, {lemma for lemma, _, _ in word_forms('шли')})
        self.assertEqual([], word_forms('мяуфыв'))

    def test_multiple_binary_versions(self):
        with tempfile.TemporaryDirectory() as tmp:
            output = Path(tmp) / 'decoded.dsl'
            for version in ('12', 'x3', 'x5'):
                with self.subTest(version=version):
                    unpack_lsd(FIXTURES / f'headingsTestDict1_{version}.lsd', output)
                    article = output.read_text(encoding='utf-8')
                    self.assertTrue(article.startswith('#NAME '))
                    self.assertIn('\n\t', article)
                    self.assertIn('Abcdefg123ZzzzZ', article)
                    self.assertIn('kjlkjkj', article)

    def test_invalid_inputs_are_rejected(self):
        with tempfile.TemporaryDirectory() as tmp:
            invalid = Path(tmp) / 'invalid.lsd'
            output = Path(tmp) / 'decoded.dsl'
            for content in (b'', b'not Lingvo' * 13, (FIXTURES / 'headingsTestDict1_x5.lsd').read_bytes()[:400]):
                invalid.write_bytes(content)
                with self.assertRaises(LsdError):
                    unpack_lsd(invalid, output)
                self.assertFalse(output.exists())


if __name__ == '__main__':
    unittest.main()
