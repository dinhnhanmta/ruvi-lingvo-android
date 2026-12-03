from . import LsdError

MAX_SYMBOLS = 131072
MAX_PREFIX_UNITS = 4194304


class BitStream:
    """A bounded cursor over bytes or a copy-on-write mmap, MSB first."""

    def __init__(self, data):
        self.data = data
        self.seek(0, len(data))

    def seek(self, start, end):
        if not 0 <= start <= end <= len(self.data):
            raise LsdError("Invalid section offset")
        self.position = start * 8
        self.end = end * 8

    def read_bits(self, width):
        if not 0 <= width <= 32 or self.position + width > self.end:
            raise LsdError("Unexpected end of dictionary section")
        if width == 0:
            return 0
        first_byte = self.position >> 3
        last_bit = self.position + width
        last_byte = (last_bit + 7) >> 3
        value = int.from_bytes(self.data[first_byte:last_byte], 'big')
        self.position = last_bit
        return (value >> (last_byte * 8 - last_bit)) & ((1 << width) - 1)

    def read_bit(self):
        if self.position >= self.end:
            raise LsdError("Unexpected end of Huffman stream")
        bit = (self.data[self.position >> 3] >> (7 - (self.position & 7))) & 1
        self.position += 1
        return bit

    def to_nearest_byte(self):
        self.position = (self.position + 7) & ~7

    def read_int(self):
        return self.read_bits(32)

    def read_symbols(self):
        count = self.read_bits(32)
        width = self.read_bits(8)
        if count > MAX_SYMBOLS or not 1 <= width <= 32:
            raise LsdError("Invalid symbol table")
        return [self.read_bits(width) for _ in range(count)]

    def read_unicode(self, size):
        # Keep UTF-16 code units while decoding: references count code units.
        if size > MAX_PREFIX_UNITS or size * 16 > self.end - self.position:
            raise LsdError("Invalid UTF-16 field length")
        return ''.join(chr(self.read_bits(16)) for _ in range(size))
