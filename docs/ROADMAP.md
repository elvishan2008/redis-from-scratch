# 로드맵

하루 한 단계. 각 단계는 테스트와 함께 PR 하나로 끝냅니다.

## 1주차 — 문자열과 만료

| 일차 | 내용 | 배울 것 |
|---|---|---|
| 1 | RESP2 파서·인코더, 인라인 명령, `PING`·`ECHO`, 서버 뼈대 | 바이트 프로토콜, 프레이밍 |
| 2 | 키 공간, `SET`·`GET`·`DEL`·`EXISTS` | 공유 상태와 동시성 방식 결정 |
| 3 | `SET` 의 `EX`·`PX`·`NX`·`XX`, `EXPIRE`·`TTL`·`PTTL`·`PERSIST` | 시간 추상화(테스트용 시계) |
| 4 | 능동 만료: 주기적으로 일부 키를 표본 추출해 지우기 | Redis 의 확률적 만료 알고리즘 |
| 5 | `INCR`·`DECR`·`INCRBY`·`DECRBY`·`APPEND`·`STRLEN` | 읽고 고쳐 쓰는 명령의 원자성 |
| 6 | 파이프라이닝 flush 최적화, `redis-benchmark` 첫 측정 | 시스템 콜 줄이기 |
| 7 | 리스트 `LPUSH`·`RPUSH`·`LPOP`·`RPOP`·`LRANGE`·`LLEN`, `WRONGTYPE` 오류 | 자료 구조 선택, 타입이 있는 값 |

## 2주차 — 자료 구조와 지속성

| 일차 | 내용 | 배울 것 |
|---|---|---|
| 8 | 해시 `HSET`·`HGET`·`HDEL`·`HGETALL`·`HLEN` | |
| 9 | `KEYS`·`SCAN`·`TYPE`·`DBSIZE`·`FLUSHALL` | 커서 기반 순회 |
| 10 | AOF 쓰기, `appendfsync always / everysec / no` | fsync 와 내구성의 비용 |
| 11 | 재시작 때 AOF 재생으로 복구, 끝이 잘린 AOF 처리 | 장애 복구 |
| 12 | AOF 재작성(`BGREWRITEAOF`) | 쓰는 중에 스냅샷 뜨기 |
| 13 | 단일 스레드 NIO 이벤트 루프 구현, 가상 스레드 방식과 벤치마크 비교 | 동시성 모델 |
| 14 | Pub/Sub `SUBSCRIBE`·`PUBLISH`·`UNSUBSCRIBE` | 서버가 먼저 보내는 메시지 |

## 그 뒤

- 블로킹 명령 `BLPOP`
- 트랜잭션 `MULTI`·`EXEC`·`WATCH`
- RDB 스냅샷 파일 형식
- 복제 `REPLICAOF`·`PSYNC`
- 정렬 집합(skip list)
