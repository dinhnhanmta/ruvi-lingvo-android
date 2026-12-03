#!/usr/bin/env python
# -*- coding: utf-8 -*-
from __future__ import (print_function)
from . import LsdError, tools

__author__ = 'sv99'

PREFIX_BITS = 8
PREFIX_MASK = (1 << PREFIX_BITS) - 1


class SymInfo:
    def __init__(self, sym_idx, size, code):
        self.sym_idx = sym_idx
        self.size = size
        self.code = code


class HuffmanNode:
    def __init__(self, left, right, parent, weight):
        self.left = left
        self.right = right
        self.parent = parent
        self.weight = weight


class LenTable:
    def __init__(self, bstr):
        self.bstr = bstr
        self._count = self.bstr.read_bits(32)
        self._bits_per_len = self.bstr.read_bits(8)
        if self._count < 2 or self._count > 131072 or not 1 <= self._bits_per_len <= 8:
            raise LsdError("Invalid Huffman table size")
        self._idx_bit_size = tools.bit_length(self._count)

        self.symidx2nodeidx = [-1 for _ in range(self._count)]
        self.nodes = [HuffmanNode(0, 0, -1, -1) for _ in range(self._count - 1)]
        root_idx = len(self.nodes) - 1
        self.next_node_position = 0
        for i in range(self._count):
            symidx = self.bstr.read_bits(self._idx_bit_size)
            length = self.bstr.read_bits(self._bits_per_len)
            if not 1 <= length <= 64 or symidx >= self._count:
                raise LsdError("Invalid Huffman symbol")
            if self.symidx2nodeidx[symidx] != -1 or not self.place_sym_idx(symidx, root_idx, length):
                raise LsdError("Invalid Huffman table")
        self._prefixes = self._build_prefixes()

    def _build_prefixes(self):
        prefixes = []
        for prefix in range(PREFIX_MASK + 1):
            child = len(self.nodes)
            for width in range(1, PREFIX_BITS + 1):
                node = self.nodes[child - 1]
                child = node.right if prefix & (1 << (PREFIX_BITS - width)) else node.left
                if child <= 0:
                    break
            prefixes.append((child, width))
        return prefixes

    def place_sym_idx(self, sym_idx, node_idx, size):
        assert size > 0
        if size == 1:  # time to place
            if self.nodes[node_idx].left == 0:
                self.nodes[node_idx].left = -1 - sym_idx
                self.symidx2nodeidx[sym_idx] = node_idx
                return True

            if self.nodes[node_idx].right == 0:
                self.nodes[node_idx].right = -1 - sym_idx
                self.symidx2nodeidx[sym_idx] = node_idx
                return True

            return False

        if self.nodes[node_idx].left == 0:
            self.nodes[self.next_node_position] = HuffmanNode(0, 0, node_idx, -1)
            self.next_node_position += 1
            self.nodes[node_idx].left = self.next_node_position

        if self.nodes[node_idx].left > 0:
            if self.place_sym_idx(sym_idx, self.nodes[node_idx].left - 1, size - 1):
                return True

        if self.nodes[node_idx].right == 0:
            self.nodes[self.next_node_position] = HuffmanNode(0, 0, node_idx, -1)
            self.next_node_position += 1
            self.nodes[node_idx].right = self.next_node_position

        if self.nodes[node_idx].right > 0:
            if self.place_sym_idx(sym_idx, self.nodes[node_idx].right - 1, size - 1):
                return True

        return False

    def decode(self):
        stream = self.bstr
        position = stream.position
        child = len(self.nodes)
        if position + PREFIX_BITS <= stream.end:
            offset, shift = position >> 3, position & 7
            prefix = stream.data[offset]
            if shift:
                prefix = ((prefix << shift) & PREFIX_MASK) | (stream.data[offset + 1] >> (PREFIX_BITS - shift))
            child, width = self._prefixes[prefix]
            stream.position = position + width
        # Long codes and the final bits of a section still use bounded traversal.
        while child > 0:
            node = self.nodes[child - 1]
            child = node.right if stream.read_bit() else node.left
        if child == 0:
            raise LsdError("Invalid Huffman code")
        return -1 - child

    def dump(self, name):
        print("LenTable:              %s" % name)
        print("    Count:             %s" % self._count)
        print("    bitsPerLen:        %s" % self._bits_per_len)
        print("    IdxBitSize:        %s" % self._idx_bit_size)
