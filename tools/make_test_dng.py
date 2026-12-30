#!/usr/bin/env python3
"""生成 DNG 单测夹具（CFA 未压缩 / CFA 无损 JPEG / LinearRaw 3 通道无损 JPEG）。

用法：python3 tools/make_test_dng.py app/src/test/resources/raw
生成的 DNG 已用 dcraw 交叉验证过可正常解出（无损 JPEG 与未压缩结果逐像素一致）。
仅依赖 Python 标准库。
"""
import struct, math, sys, os

# XYZ D65 -> linear sRGB, Bradford D50->D65 (same as Kotlin)
XYZ_TO_SRGB = [[3.2406,-1.5372,-0.4986],[-0.9689,1.8758,0.0415],[0.0557,-0.2040,1.0570]]
D50_TO_D65 = [[0.9555766,-0.0230393,0.0631636],[-0.0282895,1.0099416,0.0210077],[0.0122982,-0.0204830,1.3299098]]
def mul(a,b):
    return [[sum(a[i][k]*b[k][j] for k in range(3)) for j in range(3)] for i in range(3)]
XYZ_D50_TO_SRGB = mul(XYZ_TO_SRGB, D50_TO_D65)
# Kotlin applies matrix = XYZ_D50_TO_SRGB * inv(ColorMatrix1); want identity => ColorMatrix1 = XYZ_D50_TO_SRGB
COLOR_MATRIX1 = XYZ_D50_TO_SRGB

W,H = 64,48
WHITE = 16383

def scene(x,y):
    # linear sRGB scene, smooth gradients + sinus texture
    u = x/(W-1); v = y/(H-1)
    r = 0.08 + 0.62*u + 0.08*math.sin(v*math.pi*3)
    g = 0.10 + 0.55*v + 0.06*math.sin(u*math.pi*4)
    b = 0.12 + 0.45*(1-u) + 0.05*math.cos(v*math.pi*2)
    return [min(max(c,0.0),1.0) for c in (r,g,b)]

def raw_samples():
    pattern = [[0,1],[1,2]]  # RGGB
    vals = []
    for y in range(H):
        for x in range(W):
            c = pattern[y%2][x%2]
            vals.append(int(round(scene(x,y)[c]*WHITE)))
    return vals

# ---------------- lossless JPEG (SOF3) encoder ----------------
class BitWriter:
    def __init__(self):
        self.out = bytearray(); self.buf = 0; self.n = 0
    def write(self, value, nbits):
        for i in range(nbits-1, -1, -1):
            bit = (value >> i) & 1
            self.buf = (self.buf << 1) | bit; self.n += 1
            if self.n == 8:
                self.out.append(self.buf)
                if self.buf == 0xFF: self.out.append(0x00)
                self.buf = 0; self.n = 0
    def flush(self):
        if self.n > 0:
            self.buf = (self.buf << (8-self.n)) | ((1 << (8-self.n)) - 1)
            self.out.append(self.buf)
            if self.buf == 0xFF: self.out.append(0x00)
            self.buf = 0; self.n = 0

def encode_ljpeg(vals, width, height, precision=16, predictor=1):
    w = BitWriter()
    vpred = 1 << (precision - 1)
    for y in range(height):
        for x in range(width):
            i = y*width+x
            if x == 0:
                pred = vpred
            elif y == 0:
                pred = vals[i-1]
            else:
                ra = vals[i-1]; rb = vals[i-width]; rc = vals[i-width-1]
                if predictor==1: pred = ra
                elif predictor==2: pred = rb
                elif predictor==3: pred = rc
                elif predictor==4: pred = ra+rb-rc
                elif predictor==5: pred = ra + ((rb-rc)>>1)
                elif predictor==6: pred = rb + ((ra-rc)>>1)
                else: pred = (ra+rb)>>1
            diff = vals[i]-pred
            if diff == 0:
                s = 0; bits = 0
            else:
                ad = abs(diff)
                s = ad.bit_length()
                bits = diff if diff > 0 else diff + (1<<s) - 1
            assert s <= 15, (i, diff, s)
            # fixed 5-bit Huffman code for symbol s (symbols 0..16)
            w.write(s, 5)
            if s > 0: w.write(bits, s)
            if x == 0:
                vpred = vals[i]
    w.flush()
    scan = bytes(w.out)
    out = bytearray()
    out += b'\xFF\xD8'
    # DHT: DC table 0, 17 codes of length 5
    counts = [0,0,0,0,17,0,0,0,0,0,0,0,0,0,0,0]
    dht = bytes([0x00]) + bytes(counts) + bytes(range(17))
    out += b'\xFF\xC4' + struct.pack('>H', len(dht)+2) + dht
    # SOF3
    sof = bytes([precision]) + struct.pack('>HH', height, width) + bytes([1, 1, 0x11, 0])
    out += b'\xFF\xC3' + struct.pack('>H', len(sof)+2) + sof
    # SOS: Ns=1, Cs=1, TdTa=0, Ss=predictor, Se=0, AhAl=0
    sos = bytes([1, 1, 0x00, predictor, 0, 0])
    out += b'\xFF\xDA' + struct.pack('>H', len(sos)+2) + sos
    out += scan
    out += b'\xFF\xD9'
    return bytes(out)

def huff_values(tid):
    """三张不同的 5bit 码表（符号 0..16 的排列不同），用于验证解码器按分量选对表"""
    if tid == 0:
        return list(range(17))
    if tid == 1:
        return list(range(16, -1, -1))
    return [(i * 7) % 17 for i in range(17)]

def encode_ljpeg_rgb(planes, width, height, precision=8, predictor=1):
    """3 分量交织无损 JPEG（SOF3），每个分量使用独立 DC Huffman 表 0/1/2"""
    w = BitWriter()
    vpred = [1 << (precision - 1)] * 3
    tables = [huff_values(t) for t in range(3)]
    # 每个符号在对应表里的码字索引（表都是 17 个 5bit 码）
    code_of = [[vals.index(s) for s in range(17)] for vals in tables]
    for y in range(height):
        for x in range(width):
            i = y * width + x
            for c in range(3):
                v = planes[c]
                if x == 0:
                    pred = vpred[c]
                elif y == 0:
                    pred = v[i - 1]
                else:
                    ra = v[i - 1]; rb = v[i - width]; rc = v[i - width - 1]
                    if predictor == 1: pred = ra
                    elif predictor == 2: pred = rb
                    elif predictor == 3: pred = rc
                    elif predictor == 4: pred = ra + rb - rc
                    elif predictor == 5: pred = ra + ((rb - rc) >> 1)
                    elif predictor == 6: pred = rb + ((ra - rc) >> 1)
                    else: pred = (ra + rb) >> 1
                diff = v[i] - pred
                if diff == 0:
                    s = 0; bits = 0
                else:
                    ad = abs(diff)
                    s = ad.bit_length()
                    bits = diff if diff > 0 else diff + (1 << s) - 1
                assert s <= 16
                w.write(code_of[c][s], 5)
                if s > 0: w.write(bits, s)
                if x == 0:
                    vpred[c] = v[i]
    w.flush()
    scan = bytes(w.out)
    out = bytearray()
    out += b'\xFF\xD8'
    counts = [0, 0, 0, 0, 17, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0]
    dht = bytearray()
    for tid in range(3):
        dht += bytes([tid]) + bytes(counts) + bytes(huff_values(tid))
    out += b'\xFF\xC4' + struct.pack('>H', len(dht) + 2) + dht
    sof = bytes([precision]) + struct.pack('>HH', height, width) + bytes([3])
    for c in range(3):
        sof += bytes([c, 0x11, 0])
    out += b'\xFF\xC3' + struct.pack('>H', len(sof) + 2) + sof
    # SOS: Ns=3，Td 在高半字节（0x00 / 0x10 / 0x20）
    sos = bytes([3])
    for c in range(3):
        sos += bytes([c, c << 4])
    sos += bytes([predictor, 0, 0])
    out += b'\xFF\xDA' + struct.pack('>H', len(sos) + 2) + sos
    out += scan
    out += b'\xFF\xD9'
    return bytes(out)

# ---------------- TIFF / DNG builder ----------------
TYPE_SIZE = {1:1, 2:1, 3:2, 4:4, 5:8, 10:8}
def pack_entry(tag, typ, values, data_bytes=None):
    if data_bytes is not None:
        return (tag, typ, len(data_bytes), data_bytes)
    if typ == 2:
        b = values.encode('ascii') + b'\x00'
        return (tag, typ, len(b), b)
    if typ == 3:
        b = b''.join(struct.pack('<H', v & 0xFFFF) for v in values)
    elif typ == 4:
        b = b''.join(struct.pack('<I', v & 0xFFFFFFFF) for v in values)
    elif typ == 1:
        b = bytes(values)
    elif typ == 5:
        b = b''.join(struct.pack('<II', n, d) for n,d in values)
    elif typ == 10:
        b = b''.join(struct.pack('<ii', n, d) for n,d in values)
    else:
        raise ValueError(typ)
    return (tag, typ, len(values), b)

def build_dng(path, compression, predictor=1):
    vals = raw_samples()
    raw_bytes = b''.join(struct.pack('<H', v) for v in vals)
    if compression == 1:
        data = raw_bytes
    else:
        data = encode_ljpeg(vals, W, H, 16, predictor)

    entries = []
    entries.append(pack_entry(254, 4, [0]))
    entries.append(pack_entry(256, 4, [W]))
    entries.append(pack_entry(257, 4, [H]))
    entries.append(pack_entry(258, 3, [16]))
    entries.append(pack_entry(259, 3, [compression]))
    entries.append(pack_entry(262, 3, [32803]))
    entries.append(pack_entry(271, 2, "TestCam"))
    entries.append(pack_entry(272, 2, "Simulator"))
    entries.append(pack_entry(274, 3, [1]))
    entries.append(pack_entry(277, 3, [1]))
    entries.append(pack_entry(278, 4, [H]))
    entries.append(pack_entry(284, 3, [1]))
    entries.append(pack_entry(33421, 3, [2,2]))
    entries.append(pack_entry(33422, 1, [0,1,1,2]))
    entries.append(pack_entry(50706, 1, [1,4,0,0]))
    entries.append(pack_entry(50707, 1, [1,1,0,0]))
    entries.append(pack_entry(50708, 2, "TestCam Simulator"))
    entries.append(pack_entry(50710, 1, [0,1,2]))
    entries.append(pack_entry(50711, 3, [1]))
    entries.append(pack_entry(50714, 4, [0]))
    entries.append(pack_entry(50717, 4, [WHITE]))
    entries.append(pack_entry(50719, 3, [0,0]))
    entries.append(pack_entry(50720, 4, [W,H]))
    cm = []
    for row in COLOR_MATRIX1:
        for v in row:
            # rational with denominator 1e6
            cm.append((v, 1.0))
    # use SRATIONAL with denominator 1000000
    cm_r = [(int(round(v*1000000)), 1000000) for row in COLOR_MATRIX1 for v in row]
    entries.append(pack_entry(50721, 10, cm_r))
    entries.append(pack_entry(50728, 5, [(1,1),(1,1),(1,1)]))
    entries.append(pack_entry(50730, 10, [(0,1)]))
    entries.append(pack_entry(50778, 3, [21]))
    entries.append(pack_entry(50829, 4, [0,0,H,W]))
    # StripOffsets(273), StripByteCounts(279) need final offsets -> placeholders
    entries.append((273, 4, 1, struct.pack('<I', 0)))
    entries.append((279, 4, 1, struct.pack('<I', len(data))))
    entries.sort(key=lambda e: e[0])

    n = len(entries)
    ifd_offset = 8
    ifd_size = 2 + n*12 + 4
    cursor = ifd_offset + ifd_size
    # layout external data
    ext = bytearray()
    packed_entries = []
    for tag, typ, count, b in entries:
        if len(b) <= 4:
            packed_entries.append((tag, typ, count, b, None))
        else:
            packed_entries.append((tag, typ, count, b, cursor))
            ext += b
            cursor += len(b)
    data_offset = cursor
    out = bytearray()
    out += b'II' + struct.pack('<HI', 42, ifd_offset)
    out += struct.pack('<H', n)
    for tag, typ, count, b, off in packed_entries:
        if tag == 273:
            out += struct.pack('<HHII', tag, typ, count, data_offset)
        elif len(b) <= 4:
            out += struct.pack('<HHI', tag, typ, count) + b + b'\x00'*(4-len(b))
        else:
            out += struct.pack('<HHII', tag, typ, count, off)
    out += struct.pack('<I', 0)
    out += ext
    out += data
    open(path,'wb').write(out)
    print(path, len(out), 'data', len(data))

def layout_ifd(entries, ifd_off):
    """把一组 IFD 条目按升序排好、外部数据紧跟其后摆放；返回文件字节与各条目位置"""
    entries = sorted(entries, key=lambda e: e[0])
    n = len(entries)
    ifd_len = 2 + n * 12 + 4
    cursor = ifd_off + ifd_len
    ext = bytearray()
    meta = []
    for tag, typ, count, blob in entries:
        if len(blob) <= 4:
            meta.append((tag, typ, count, blob, None))
        else:
            meta.append((tag, typ, count, blob, cursor))
            ext += blob
            cursor += len(blob)
    ifd = bytearray(struct.pack('<H', n))
    for tag, typ, count, blob, off in meta:
        if off is None:
            ifd += struct.pack('<HHI', tag, typ, count) + blob + b'\x00' * (4 - len(blob))
        else:
            ifd += struct.pack('<HHII', tag, typ, count, off)
    ifd += struct.pack('<I', 0)
    return bytes(ifd), bytes(ext), cursor, meta, entries

def build_linear_dng(path):
    """LinearRaw 3 通道（8bit + LinearizationTable）＋ 多分量无损 JPEG Tile，
    结构模仿 Adobe Lightroom 转换出的 DNG：主图在 SubIFD，DNG 标签在 IFD0。"""
    TILE = 16
    lin_table = [min(65535, round(i * 65535 / 255)) for i in range(256)]
    # 3 通道线性 RGB 平面（存入 8bit 索引，经线性化表还原 16bit 线性值）
    planes = [[], [], []]
    for y in range(H):
        for x in range(W):
            s = scene(x, y)
            for c in range(3):
                planes[c].append(int(round(s[c] * 255)))
    tiles = []
    for ty in range(H // TILE):
        for tx in range(W // TILE):
            tp = [[], [], []]
            for yy in range(TILE):
                for xx in range(TILE):
                    i = (ty * TILE + yy) * W + (tx * TILE + xx)
                    for c in range(3):
                        tp[c].append(planes[c][i])
            tiles.append(encode_ljpeg_rgb(tp, TILE, TILE, 8, 1))

    cm_r = [(int(round(v * 1000000)), 1000000) for row in COLOR_MATRIX1 for v in row]
    ifd0_entries = [
        pack_entry(274, 3, [1]),
        pack_entry(330, 4, [0]),  # SubIFDs 偏移占位，稍后回填
        pack_entry(50706, 1, [1, 4, 0, 0]),
        pack_entry(50707, 1, [1, 1, 0, 0]),
        pack_entry(50708, 2, "TestCam Linear"),
        pack_entry(50717, 3, [65535, 65535, 65535]),
        pack_entry(50721, 10, cm_r),
        pack_entry(50728, 5, [(1, 1), (1, 1), (1, 1)]),
        pack_entry(50730, 10, [(0, 1)]),
    ]
    sub_entries = [
        pack_entry(254, 4, [0]),
        pack_entry(256, 4, [W]),
        pack_entry(257, 4, [H]),
        pack_entry(258, 3, [8, 8, 8]),
        pack_entry(259, 3, [7]),
        pack_entry(262, 3, [34892]),
        pack_entry(277, 3, [3]),
        pack_entry(284, 3, [1]),
        pack_entry(322, 4, [TILE]),
        pack_entry(323, 4, [TILE]),
        pack_entry(324, 4, [0] * len(tiles)),  # TileOffsets 占位
        pack_entry(325, 4, [len(t) for t in tiles]),
        pack_entry(50712, 3, lin_table),
        pack_entry(50713, 3, [1, 1]),
        pack_entry(50714, 5, [(0, 1), (0, 1), (0, 1)]),
        pack_entry(50719, 5, [(0, 1), (0, 1)]),
        pack_entry(50720, 5, [(W, 1), (H, 1)]),
    ]

    ifd0_off = 8
    ifd0_bytes, ifd0_ext, cursor, _, ifd0_sorted = layout_ifd(ifd0_entries, ifd0_off)
    sub_off = cursor
    sub_bytes, sub_ext, cursor, sub_meta, _ = layout_ifd(sub_entries, sub_off)
    tile_data_off = cursor

    # 回填 IFD0 的 SubIFDs 指针（count=1，值内联在条目里）
    idx330 = [e[0] for e in ifd0_sorted].index(330)
    ifd0_buf = bytearray(ifd0_bytes)
    struct.pack_into('<I', ifd0_buf, 2 + idx330 * 12 + 8, sub_off)

    # 回填 SubIFD 的 TileOffsets 外部数组
    sub_ext_buf = bytearray(sub_ext)
    tile_off_blob = None
    for tag, typ, count, blob, off in sub_meta:
        if tag == 324:
            tile_off_blob = off - (sub_off + len(sub_bytes))
    assert tile_off_blob is not None
    tile_offsets = []
    tc = tile_data_off
    for t in tiles:
        tile_offsets.append(tc)
        tc += len(t)
    struct.pack_into('<' + 'I' * len(tiles), sub_ext_buf, tile_off_blob, *tile_offsets)

    out = bytearray()
    out += b'II' + struct.pack('<HI', 42, ifd0_off)
    out += ifd0_buf
    out += ifd0_ext
    out += sub_bytes
    out += sub_ext_buf
    for t in tiles:
        out += t
    open(path, 'wb').write(out)
    print(path, len(out), 'tiles', len(tiles))

if __name__ == "__main__":
    out_dir = sys.argv[1] if len(sys.argv) > 1 else "app/src/test/resources/raw"
    os.makedirs(out_dir, exist_ok=True)
    build_dng(os.path.join(out_dir, "test_uncompressed.dng"), 1)
    build_dng(os.path.join(out_dir, "test_ljpeg_pred1.dng"), 7, 1)
    build_dng(os.path.join(out_dir, "test_ljpeg_pred4.dng"), 7, 4)
    build_linear_dng(os.path.join(out_dir, "test_linearraw_ljpeg.dng"))
