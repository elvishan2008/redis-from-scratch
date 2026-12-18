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
```

## 진행 현황

| 일차 | 내용 | 상태 |
|---|---|---|
| 1 | RESP2 파서·인코더, 인라인 명령, `PING`·`ECHO`, 가상 스레드 서버 | 완료 |
| 2 | 인메모리 키 공간, `SET`·`GET`·`DEL`·`EXISTS` | 다음 |

전체 계획은 [docs/ROADMAP.md](docs/ROADMAP.md) 에 있습니다.

## 구조

```
protocol/  RESP 값 타입, 읽기(RespReader), 쓰기(RespWriter)
command/   명령 인터페이스와 이름으로 찾는 디스패처
server/    TCP 서버(연결마다 가상 스레드)
```

## 설계 메모

- **바이너리 안전.** 키와 값은 `String` 이 아니라 `byte[]` 로 다룹니다. Redis 의 bulk string 은 아무 바이트나 담을 수 있습니다.
- **인라인 명령 지원.** `nc` 나 telnet 으로 `PING` 만 쳐도 동작합니다. 첫 바이트가 RESP 타입 기호가 아니면 공백으로 나눈 한 줄 명령으로 읽습니다.
- **프로토콜 오류 뒤에는 연결을 끊습니다.** 잘못된 길이를 받으면 어디서 다음 값이 시작하는지 알 수 없기 때문입니다. Redis 도 같은 방식입니다.
- **1일차는 가장 단순한 모델로 시작합니다.** 연결마다 가상 스레드를 하나씩 쓰고 응답마다 flush 합니다. Redis 는 명령을 단일 스레드에서 처리하므로, 키 공간이 생기는 2일차에 동시성 방식을 정하고 13일차에 이벤트 루프와 벤치마크로 비교합니다.
