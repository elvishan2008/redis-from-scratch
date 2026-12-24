# redis-from-scratch

Java 21로 Redis 호환 서버를 처음부터 만듭니다. 하루에 한 걸음씩, 커밋 단위로 진행합니다.

목표는 Redis 를 대체하는 것이 아니라, 직접 만들면서 아래를 손으로 익히는 것입니다.

- 바이트 단위 프로토콜 파싱(RESP)과 파이프라이닝
- 동시성 모델: 연결마다 가상 스레드 vs 단일 스레드 이벤트 루프
- 키 만료(지연 삭제와 능동 삭제)
- 디스크 지속성(AOF, 스냅샷)과 장애 뒤 복구
- 복제

외부 라이브러리 없이 JDK 만 씁니다(테스트만 JUnit 5).

## 실행

```bash
./mvnw verify                                        # 빌드와 테스트
java -jar target/redis-from-scratch-0.1.0-SNAPSHOT.jar   # 기본 포트 6380
```

실제 Redis 와 겹치지 않게 기본 포트는 6380 입니다.

```bash
redis-cli -p 6380 ping                    # PONG
printf 'ECHO hello\r\n' | nc localhost 6380  # $5 hello
redis-cli -p 6380 set greeting hello      # OK
redis-cli -p 6380 get greeting            # "hello"
redis-cli -p 6380 set lock me nx px 5000  # OK, 5초 안에 다시 하면 (nil)
redis-cli -p 6380 pttl lock               # 남은 밀리초
```

## 진행 현황

| 일차 | 내용 | 상태 |
|---|---|---|
| 1 | RESP2 파서·인코더, 인라인 명령, `PING`·`ECHO`, 가상 스레드 서버 | 완료 |
| 2 | 인메모리 키 공간, `SET`·`GET`·`DEL`·`EXISTS`, 명령 단위 원자성 | 완료 |
| 3 | `SET` 의 `EX`·`PX`·`NX`·`XX`, `EXPIRE`·`TTL`·`PTTL`·`PERSIST`, 지연 만료 | 완료 |
| 4 | 능동 만료: 아무도 찾지 않는 만료 키 지우기 | 다음 |

전체 계획은 [docs/ROADMAP.md](docs/ROADMAP.md) 에 있습니다.

## 구조

```
protocol/  RESP 값 타입, 읽기(RespReader), 쓰기(RespWriter)
command/   명령 인터페이스, 이름으로 찾는 디스패처, 키 공간 명령, 만료 명령
store/     키(Key)와 만료 시각을 가진 인메모리 키 공간(Keyspace)
server/    TCP 서버(연결마다 가상 스레드)
```

## 설계 메모

- **바이너리 안전.** 키와 값은 `String` 이 아니라 `byte[]` 로 다룹니다. Redis 의 bulk string 은 아무 바이트나 담을 수 있습니다.
- **인라인 명령 지원.** `nc` 나 telnet 으로 `PING` 만 쳐도 동작합니다. 첫 바이트가 RESP 타입 기호가 아니면 공백으로 나눈 한 줄 명령으로 읽습니다.
- **프로토콜 오류 뒤에는 연결을 끊습니다.** 잘못된 길이를 받으면 어디서 다음 값이 시작하는지 알 수 없기 때문입니다. Redis 도 같은 방식입니다.
- **1일차는 가장 단순한 모델로 시작합니다.** 연결마다 가상 스레드를 하나씩 쓰고 응답마다 flush 합니다. 13일차에 단일 스레드 이벤트 루프를 만들어 벤치마크로 비교합니다.
- **명령은 한 번에 하나씩 실행합니다(2일차).** 읽기와 쓰기는 연결마다 따로 하고, 명령 실행만 잠금 하나로 줄을 세웁니다. `ConcurrentHashMap` 은 맵 접근 하나만 원자적이라 `EXISTS k k` 가 중간에 끼어든 `DEL` 때문에 1 을 돌려줄 수 있습니다. Redis 에서는 0 아니면 2 입니다. `synchronized` 대신 `ReentrantLock` 을 쓴 것은 Java 21 에서 `synchronized` 가 가상 스레드를 캐리어 스레드에 고정하기 때문입니다.
- **키는 `byte[]` 를 감싼 `Key` 입니다.** 배열은 내용이 아니라 동일성으로 비교되어 그대로는 맵의 키가 될 수 없습니다. `String` 으로 바꾸면 UTF-8 이 아닌 서로 다른 키가 하나로 합쳐집니다.
- **시각은 명령마다 한 번만 읽습니다(3일차).** 키를 찾을 때마다 시계를 보면 `EXISTS k k` 의 두 조회 사이에 키가 만료되어 1 이 나올 수 있습니다. 2일차에 잠금으로 막은 것과 같은 모양의 문제입니다. 그래서 키 공간은 시계를 모르고, 디스패처가 명령을 실행하기 직전에 `advanceTo(now)` 로 시각을 넘겨줍니다.
- **만료 테스트는 `sleep` 하지 않습니다.** 디스패처가 JDK 의 `InstantSource` 를 받으므로, 테스트는 손으로 넘기는 시계를 넣고 10초를 바로 건너뜁니다.
- **만료된 키는 찾을 때 지웁니다(지연 만료).** 다시 찾지 않는 키는 만료된 뒤에도 메모리에 남습니다. 4일차의 능동 만료가 이 키들을 치웁니다.
- **`SET` 과 `EXPIRE` 는 0 이하의 시간을 다르게 다룹니다.** `SET k v EX 0` 은 오류이고, `EXPIRE k 0` 은 키를 지우고 1 을 돌려줍니다. Redis 와 같습니다.
- **`TTL` 은 반올림합니다.** 400ms 남은 키의 `TTL` 은 0 이지만 키는 아직 있습니다. 정확한 값은 `PTTL` 로 봅니다.
- **아직 없는 옵션은 거절합니다.** `SET k v KEEPTTL` 은 `ERR syntax error`, `EXPIRE k 10 GT` 는 `ERR Unsupported option GT` 입니다. 조용히 무시하면 만료 시각이 뜻과 다르게 남습니다.
