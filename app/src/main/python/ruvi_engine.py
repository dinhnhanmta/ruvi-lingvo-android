"""Android entry points for dictionary import and Russian morphology."""

import mmap
import struct
from pathlib import Path

from lingvoreader import LsdError
from lingvoreader.articleheading import ArticleHeading
from lingvoreader.bitstream import BitStream
from lingvoreader.decoder import (AbbreviationDictionaryDecoder, SystemDictionaryDecoder13,
                                   SystemDictionaryDecoder14, UserDictionaryDecoder)
from lingvoreader.x6 import xor_pad
from ruvi_morphology import lemmas, word_forms

DECODERS = {
    0x110001: UserDictionaryDecoder,
    0x120001: UserDictionaryDecoder,
    0x131001: SystemDictionaryDecoder13,
    0x132001: UserDictionaryDecoder,
    0x141004: SystemDictionaryDecoder14,
    0x142001: UserDictionaryDecoder,
    0x145001: AbbreviationDictionaryDecoder,
    0x151005: SystemDictionaryDecoder14,
    0x152001: UserDictionaryDecoder,
    0x155001: AbbreviationDictionaryDecoder,
}
HEADER = struct.Struct('<8s9I4H')
PAGE_SIZE = 512
MAX_ARTICLE_UNITS = 1048576
MAX_OUTPUT_BYTES = 1073741824


def unpack_lsd(input_path, output_path):
    if Path(input_path).stat().st_size < HEADER.size:
        raise LsdError('Tệp LSD bị cắt hoặc trống.')
    with open(input_path, 'rb') as binary, mmap.mmap(binary.fileno(), 0, access=mmap.ACCESS_COPY) as data:
        try:
            _write_dsl(data, output_path)
        except (AssertionError, IndexError, struct.error, OverflowError, RecursionError) as error:
            raise LsdError('Dữ liệu LSD bị hỏng hoặc sử dụng biến thể chưa hỗ trợ.') from error


def _write_dsl(data, output_path):
    (magic, version, _, _, entry_count, _, encoder_offset, article_offset,
     pages_offset, _, last_page, _, _, _) = HEADER.unpack_from(data)
    if magic != b'LingVo\x00\x00':
        raise LsdError('Tệp không có định dạng ABBYY Lingvo LSD.')
    if version not in DECODERS:
        raise LsdError(f'Chưa hỗ trợ phiên bản LSD 0x{version:X}.')
    if not HEADER.size < encoder_offset < article_offset <= pages_offset < len(data):
        raise LsdError('Bảng chỉ mục LSD bị hỏng.')
    pages_end = pages_offset + PAGE_SIZE * (last_page + 1)
    if pages_end > len(data) or not 1 <= entry_count <= 2000000:
        raise LsdError('Chỉ mục LSD không hợp lệ hoặc có quá nhiều mục từ.')
    name_len = data[HEADER.size] * 2
    name_start = HEADER.size + 1
    if name_start + name_len > encoder_offset:
        raise LsdError('Tên từ điển LSD bị hỏng.')
    name = data[name_start:name_start + name_len].decode('utf-16-le', errors='replace')

    stream = BitStream(data)
    if version == 0x151005:
        _unmask_x6(data, encoder_offset, article_offset)
    stream.seek(encoder_offset, article_offset)
    decoder = DECODERS[version](stream)
    decoder.read()
    headings = _read_headings(stream, decoder, pages_offset, pages_end, entry_count)
    offsets = sorted(headings)
    article_bytes = pages_offset - article_offset
    if not offsets or offsets[0] < 0 or offsets[-1] >= article_bytes:
        raise LsdError('Vị trí mục từ LSD không hợp lệ.')

    with open(output_path, 'wb') as output:
        output.write(f'#NAME "{name.replace(chr(34), "’").strip()}"\n'.encode('utf-8'))
        written = output.tell()
        for index, reference in enumerate(offsets):
            start = article_offset + reference
            end = article_offset + offsets[index + 1] if index + 1 < len(offsets) else pages_offset
            if version == 0x151005:
                _unmask_x6(data, start, end)
            stream.seek(start, end)
            size = stream.read_bits(16)
            if size == 0xFFFF:
                size = stream.read_int()
            if size > MAX_ARTICLE_UNITS:
                raise LsdError('Mục từ LSD vượt quá kích thước có thể nhập.')
            article = _to_unicode(decoder.decode_article(size))
            if not article.strip():
                continue
            article = article.replace('\r\n', '\n').replace('\r', '\n')
            title = '\n'.join(_to_unicode(value) for value in headings[reference])
            record = (title + '\n\t' + article.replace('\n', '\n\t') + '\n').encode('utf-8')
            written += len(record)
            if written > MAX_OUTPUT_BYTES:
                raise LsdError('Nội dung LSD sau giải nén vượt quá 1 GiB.')
            output.write(record)


def _read_headings(stream, decoder, pages_offset, pages_end, entry_count):
    headings = {}
    count = 0
    for start in range(pages_offset, pages_end, PAGE_SIZE):
        stream.seek(start, start + PAGE_SIZE)
        if not stream.read_bit():
            continue
        for _ in range(4):
            stream.read_bits(16)
        page_count = stream.read_bits(16)
        stream.to_nearest_byte()
        prefix = ''
        for _ in range(page_count):
            heading = ArticleHeading()
            prefix = heading.read(decoder, stream, prefix)
            headings.setdefault(heading.reference, []).append(heading.headings[0].ext_text)
            count += 1
            if count > entry_count:
                raise LsdError('Số tiêu đề LSD không khớp với chỉ mục.')
    if count != entry_count:
        raise LsdError('Số tiêu đề LSD không khớp với chỉ mục.')
    return headings


def _to_unicode(units):
    return units.encode('utf-16-le', errors='surrogatepass').decode('utf-16-le', errors='replace')


def _unmask_x6(data, start, end):
    key = 0x7F
    for index in range(start, end):
        value = data[index]
        data[index] = value ^ key
        key = xor_pad[value]
