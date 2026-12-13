#!/usr/bin/env python3
"""docs/performance/results/*.json에서 p95 막대 그래프(SVG)를 만든다. 쓰기: python3 chart.py > ../docs/performance/p95.svg"""
import json, pathlib

STEPS = [("1-no-index", "1. 인덱스·캐시 없이"), ("2a-original-index", "2a. 처음 만든 인덱스"),
         ("2b-new-index", "2b. 고친 쿼리와 인덱스"), ("3-cache", "3. 캐시까지")]
SCENARIOS = [("rush", "마감 임박 목록"), ("filter", "필터 조합")]
COLORS = ["#9CA3AF", "#DC2626", "#EA580C", "#C2410C"]
here = pathlib.Path(__file__).parent.parent / "docs" / "performance" / "results"

def p95(label, scenario):
    f = here / f"{label}-{scenario}.json"
    return json.loads(f.read_text())["list"]["p(95)"] if f.exists() else None

W, H, LEFT, TOP, BAR, GAP = 760, 356, 150, 50, 26, 8
top = max(v for s, _ in SCENARIOS for l, _ in STEPS if (v := p95(l, s)))
scale = (W - LEFT - 110) / top
out = [f'<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 {W} {H}" font-family="sans-serif" font-size="13">',
       f'<rect width="{W}" height="{H}" fill="#fff"/>',
       f'<text x="{LEFT}" y="24" font-size="15" font-weight="bold">공모전 목록 API p95 응답 시간 (동시 100명, ms)</text>']
goal = LEFT + 200 * scale
out.append(f'<line x1="{goal:.0f}" y1="{TOP - 8}" x2="{goal:.0f}" y2="{H - 20}" stroke="#16A34A" stroke-dasharray="4 4"/>')
out.append(f'<text x="{goal + 4:.0f}" y="{H - 8}" fill="#16A34A">목표 200ms</text>')
y = TOP
for s, sname in SCENARIOS:
    out.append(f'<text x="8" y="{y + 16}" font-weight="bold">{sname}</text>')
    for (l, lname), color in zip(STEPS, COLORS):
        v = p95(l, s)
        if v is None:
            continue
        out.append(f'<text x="{LEFT - 6}" y="{y + 44}" text-anchor="end" font-size="11" fill="#4B5563">{lname}</text>')
        out.append(f'<rect x="{LEFT}" y="{y + 28}" width="{max(v * scale, 2):.1f}" height="{BAR - 4}" fill="{color}"/>')
        out.append(f'<text x="{LEFT + v * scale + 6:.1f}" y="{y + 44}">{v:,.0f}</text>')
        y += BAR + GAP - 6
    y += 36
out.append('</svg>')
print("\n".join(out))
