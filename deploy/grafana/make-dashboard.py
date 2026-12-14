#!/usr/bin/env python3
"""Grafana 대시보드 파일(dashboards/yeollimpyo.json)을 만든다. 패널을 고칠 때는 이 파일을 고치고 다시 돌린다.

    python3 deploy/grafana/make-dashboard.py
"""
import json
import pathlib

DS = {"type": "prometheus", "uid": "prometheus"}
PANELS = [
    # (제목, 단위, [(식, 범례)], 설명)
    ("요청 수 (초당)", "reqps", [
        ('sum(rate(http_server_requests_seconds_count{uri!~"/actuator.*"}[2m]))', "전체"),
        ('sum(rate(http_server_requests_seconds_count{uri=~"/api/v1/contests.*"}[2m]))', "공모전 API"),
    ], "앱이 받은 요청. 상태 확인 주소는 뺐다."),
    ("응답 시간 p95", "s", [
        ('histogram_quantile(0.95, sum by (le) (rate(http_server_requests_seconds_bucket{uri!~"/actuator.*"}[5m])))', "전체 p95"),
        ('histogram_quantile(0.95, sum by (le) (rate(http_server_requests_seconds_bucket{uri="/api/v1/contests"}[5m])))', "공모전 목록 p95"),
        ('histogram_quantile(0.5, sum by (le) (rate(http_server_requests_seconds_bucket{uri!~"/actuator.*"}[5m])))', "전체 가운데 값"),
    ], "목표: 목록 p95 200ms 이하(브리프 12절)."),
    ("오류율 (5xx)", "percentunit", [
        ('sum(rate(http_server_requests_seconds_count{status=~"5.."}[5m])) / clamp_min(sum(rate(http_server_requests_seconds_count[5m])), 0.001)', "5xx 비율"),
        ('sum(rate(http_server_requests_seconds_count{status="429"}[5m])) / clamp_min(sum(rate(http_server_requests_seconds_count[5m])), 0.001)', "429 비율"),
    ], "서버 잘못으로 실패한 요청의 비율."),
    ("JVM 메모리 (힙)", "bytes", [
        ('sum by (color) (jvm_memory_used_bytes{area="heap"})', "쓰는 중 {{color}}"),
        ('sum by (color) (jvm_memory_max_bytes{area="heap"})', "한도 {{color}}"),
    ], "쓰는 양이 한도에 붙어 내려오지 않으면 메모리가 모자란 것이다."),
    ("GC 멈춤 시간 (초당)", "s", [
        ('sum by (color) (rate(jvm_gc_pause_seconds_sum[5m]))', "{{color}}"),
    ], "1초 가운데 GC로 멈춘 시간."),
    ("DB 연결", "short", [
        ('sum(hikaricp_connections_active)', "쓰는 중"),
        ('sum(hikaricp_connections_idle)', "쉬는 중"),
        ('sum(hikaricp_connections_pending)', "기다리는 요청"),
        ('sum(hikaricp_connections_max)', "한도"),
    ], "기다리는 요청이 0보다 큰 채로 이어지면 연결이 모자란 것이다."),
    ("목록 캐시 적중률", "percentunit", [
        ('sum(rate(contest_list_cache_total{result="hit"}[5m])) / clamp_min(sum(rate(contest_list_cache_total[5m])), 0.001)', "적중률"),
    ], "첫 쪽 조회와 건수 조회를 함께 센 값(ADR-0025)."),
    ("떠 있는 API", "short", [
        ('up{job="yeollimpyo-api"}', "{{color}}"),
    ], "blue와 green 가운데 하나만 1인 것이 평소 모습이다. 배포 중에는 잠깐 둘 다 1."),
]


def panel(i, title, unit, targets, description):
    return {
        "id": i + 1,
        "type": "timeseries",
        "title": title,
        "description": description,
        "datasource": DS,
        "gridPos": {"h": 8, "w": 12, "x": 12 * (i % 2), "y": 8 * (i // 2)},
        "fieldConfig": {"defaults": {"unit": unit, "min": 0, "custom": {"fillOpacity": 8, "lineWidth": 2}}, "overrides": []},
        "options": {"legend": {"displayMode": "list", "placement": "bottom"}, "tooltip": {"mode": "multi"}},
        "targets": [
            {"datasource": DS, "expr": expr, "legendFormat": legend, "refId": chr(ord("A") + n)}
            for n, (expr, legend) in enumerate(targets)
        ],
    }


dashboard = {
    "uid": "yeollimpyo",
    "title": "열림표 운영",
    "tags": ["yeollimpyo"],
    "timezone": "Asia/Seoul",
    "schemaVersion": 39,
    "version": 1,
    "refresh": "30s",
    "time": {"from": "now-3h", "to": "now"},
    "panels": [panel(i, *p) for i, p in enumerate(PANELS)],
}

out = pathlib.Path(__file__).parent / "dashboards" / "yeollimpyo.json"
out.write_text(json.dumps(dashboard, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
print(f"{out} ({len(PANELS)} panels)")
