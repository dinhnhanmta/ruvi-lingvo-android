from . import LsdError


class Heading:
    def __init__(self):
        self.text = ""
        self.extensions = []

    @property
    def ext_text(self):
        if len(self.extensions) == 0:
            return self.text
        res = self.text
        offset = 0
        for idx, ext in self.extensions:
            add_braces = ext != u"\\"
            if add_braces:
                ext = u"{" + ext + u"}"

            res = res[:idx + offset] + ext + res[idx + offset:]
            if add_braces:
                offset += 2
        return res


class ArticleHeading:
    def __init__(self):
        # may by many heading for single article
        self.headings = []
        self.reference = 0
        # refernce for next arcticle, used in the x6 for encoding
        self.next_reference = 0

    def read(self, lsd_decoder, bstr, known_prefix):
        h = Heading()
        prefix_len = lsd_decoder.decode_prefix_len()
        postfix_len = lsd_decoder.decode_postfix_len()
        if prefix_len > len(known_prefix):
            raise LsdError("Invalid heading prefix length")
        h.text = known_prefix[:prefix_len]
        h.text += lsd_decoder.decode_heading(postfix_len)
        self.reference = lsd_decoder.read_reference2()
        if bstr.read_bit():
            # additional not visible formatting item in header
            # join multisymbols item
            ext_length = bstr.read_bits(8)
            if ext_length != 0:
                ext = ""
                first_idx = prev_idx = 0
                for i in range(ext_length):
                    idx = bstr.read_bits(8)
                    char = chr(bstr.read_bits(16))
                    if ext == "":
                        ext += char
                        first_idx = prev_idx = idx
                    else:
                        if prev_idx + 1 == idx:
                            # join item with sequence idx
                            ext += char
                            prev_idx = idx
                        else:
                            # other item
                            h.extensions.append((first_idx, ext))
                            ext = char
                            first_idx = prev_idx = idx
                # add last item
                h.extensions.append((first_idx, ext))
        self.headings.append(h)
        return h.text
