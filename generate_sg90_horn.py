import struct
import numpy as np


def write_binary_stl(filename, triangles):
    with open(filename, "wb") as f:
        header = b"SG90 Spline Switch Horn STL" + b"\0" * (80 - 27)
        f.write(header)
        f.write(struct.pack("<I", len(triangles)))
        for tri in triangles:
            v0, v1, v2 = tri
            n = np.cross(v1 - v0, v2 - v0)
            norm = np.linalg.norm(n)
            n = n / norm if norm > 1e-9 else np.array([0.0, 0.0, 1.0])
            f.write(struct.pack("<3f", *n))
            f.write(struct.pack("<3f", *v0))
            f.write(struct.pack("<3f", *v1))
            f.write(struct.pack("<3f", *v2))
            f.write(struct.pack("<H", 0))


def make_box(xmin, xmax, ymin, ymax, zmin, zmax):
    v = np.array([
        [xmin, ymin, zmin], [xmax, ymin, zmin], [xmax, ymax, zmin], [xmin, ymax, zmin],
        [xmin, ymin, zmax], [xmax, ymin, zmax], [xmax, ymax, zmax], [xmin, ymax, zmax],
    ], dtype=float)
    faces = [
        (0, 2, 1), (0, 3, 2),
        (4, 5, 6), (4, 6, 7),
        (0, 1, 5), (0, 5, 4),
        (2, 3, 7), (2, 7, 6),
        (0, 4, 7), (0, 7, 3),
        (1, 2, 6), (1, 6, 5),
    ]
    return [np.array([v[a], v[b], v[c]]) for a, b, c in faces]


def make_spline_tube(cx, cy, r_in_min, r_in_max, teeth, r_out, zmin, zmax):
    """내경에 teeth개 스플라인 돌기가 있는 튜브 생성"""
    tris = []
    segs = teeth * 4  # 각 이빨당 4세그먼트 (골-경사-산-경사)
    for i in range(segs):
        a0 = 2 * np.pi * i / segs
        a1 = 2 * np.pi * ((i + 1) % segs) / segs

        # 톱니 반지름 계산 (0: 골, 1: 산, 2: 산, 3: 골)
        phase0 = i % 4
        phase1 = (i + 1) % 4
        ri0 = r_in_min if phase0 in (1, 2) else r_in_max
        ri1 = r_in_min if phase1 in (1, 2) else r_in_max

        bi0 = np.array([cx + ri0 * np.cos(a0), cy + ri0 * np.sin(a0), zmin])
        bi1 = np.array([cx + ri1 * np.cos(a1), cy + ri1 * np.sin(a1), zmin])
        bo0 = np.array([cx + r_out * np.cos(a0), cy + r_out * np.sin(a0), zmin])
        bo1 = np.array([cx + r_out * np.cos(a1), cy + r_out * np.sin(a1), zmin])

        ti0 = np.array([bi0[0], bi0[1], zmax])
        ti1 = np.array([bi1[0], bi1[1], zmax])
        to0 = np.array([bo0[0], bo0[1], zmax])
        to1 = np.array([bo1[0], bo1[1], zmax])

        tris.append(np.array([bi0, bo1, bo0]))
        tris.append(np.array([bi0, bi1, bo1]))
        tris.append(np.array([ti0, to0, to1]))
        tris.append(np.array([ti0, to1, ti1]))
        tris.append(np.array([bo0, bo1, to1]))
        tris.append(np.array([bo0, to1, to0]))
        tris.append(np.array([bi0, ti1, bi1]))
        tris.append(np.array([bi0, ti0, ti1]))
    return tris


def make_tube(cx, cy, r_in, r_out, zmin, zmax, segs=48):
    return make_spline_tube(cx, cy, r_in, r_in, segs // 4, r_out, zmin, zmax)


def make_cylinder(cx, cy, r, zmin, zmax, segs=36):
    tris = []
    angles = np.linspace(0, 2 * np.pi, segs, endpoint=False)
    bc = np.array([cx, cy, zmin])
    tc = np.array([cx, cy, zmax])
    for i in range(segs):
        a0 = angles[i]
        a1 = angles[(i + 1) % segs]
        b0 = np.array([cx + r * np.cos(a0), cy + r * np.sin(a0), zmin])
        b1 = np.array([cx + r * np.cos(a1), cy + r * np.sin(a1), zmin])
        t0 = np.array([cx + r * np.cos(a0), cy + r * np.sin(a0), zmax])
        t1 = np.array([cx + r * np.cos(a1), cy + r * np.sin(a1), zmax])

        tris.append(np.array([bc, b1, b0]))
        tris.append(np.array([tc, t0, t1]))
        tris.append(np.array([b0, b1, t1]))
        tris.append(np.array([b0, t1, t0]))
    return tris


def build_horn(teeth, r_in_min, r_in_max):
    tris = []
    # 1. 중앙 허브 하부 (M2 나사 관통 홀 r=1.15 -> 직경 2.3mm, 외경 r=4.5, z=0..2.0)
    tris += make_tube(0, 0, 1.15, 4.5, 0.0, 2.0)
    # 2. 중앙 허브 상부 (스플라인 내경)
    tris += make_spline_tube(0, 0, r_in_min, r_in_max, teeth, 4.5, 2.0, 6.0)
    # 3. 단방향 일자 암
    tris += make_box(2.6, 22.0, -3.0, 3.0, 0.0, 3.5)
    # 4. 암 끝단 둥근 마감
    tris += make_cylinder(22.0, 0.0, 3.0, 0.0, 3.5)
    # 5. 막대 끝 한쪽 옆면(+Y 방향) 푸셔 돌기
    tris += make_box(17.5, 22.5, 2.5, 4.5, 0.0, 3.5)
    tris += make_cylinder(20.0, 4.5, 2.5, 0.0, 3.5)
    return tris


variants = [
    ("sg90_horn_21T_std.stl",   21, 2.275, 2.525),
    ("sg90_horn_21T_loose.stl", 21, 2.350, 2.600),
    ("sg90_horn_20T_std.stl",   20, 2.275, 2.525),
    ("sg90_horn_20T_loose.stl", 20, 2.350, 2.600),
]

for fname, teeth, rmin, rmax in variants:
    path = f"c:/Users/duni2/Documents/PPDKD/{fname}"
    tris = build_horn(teeth, rmin, rmax)
    write_binary_stl(path, tris)
    print(f"Generated {fname} ({teeth}T, {rmin*2:.2f}~{rmax*2:.2f}mm, {len(tris)} tris)")
