# jp-grader — JavaProject2 채점 테스트

학생 저장소(`jp-학번`)가 push 될 때마다 이 저장소를 통째로 내려받아
`weekNN/` 안의 테스트를 학생 프로젝트에 얹어서 돌린다.

**학생 저장소에는 이 테스트가 남지 않는다.** 여기만 고치면 전원에게 즉시 반영된다.

## 폴더 규칙

- `weekNN/` 의 `NN` 은 **챕터 번호**다. `week04` = CH04.
  요약 스크립트가 테스트의 `classname` 에서 `week(\d+)` 를 뽑아 챕터를 판단한다.
- 테스트의 패키지는 `org.example.grader.weekNN` 이어야 한다.
  워크플로가 `src/test/java/org/example/grader/weekNN/` 로 복사하기 때문이다.

## 채점 방식

코드를 문자열로 뒤지지 않는다. 학생 엔티티로 **H2 인메모리에 스키마를 실제로 만든 뒤**
`INFORMATION_SCHEMA` 를 읽어 테이블명과 컬럼명을 확인한다.
주석, 필드 순서, 게터 유무가 달라도 결과가 흔들리지 않는다.

엔티티 클래스는 `Class.forName` 으로 찾는다. 학생이 클래스 하나를 안 만들었어도
컴파일이 깨지지 않고 **그 항목만** 실패한다.

## 챕터를 추가할 때

1. `weekNN/WeekNNTest.java` 를 만든다 (패키지 `org.example.grader.weekNN`)
2. push 한다
3. 끝. 학생 쪽 조치는 없다.

지난 챕터 테스트도 계속 돌아가므로 회귀 검증이 된다.
단, 뒤 챕터에서 매핑이 바뀌어 앞 챕터 테스트가 깨지는 경우는 미리 확인할 것.
예를 들어 CH05 에서 외래 키 필드를 `@ManyToOne` 으로 바꿔도
`@JoinColumn(name = "...")` 이름이 같으면 컬럼명이 그대로라 CH04 테스트는 계속 통과한다.

## 로컬에서 시험해 보기

```
mvn -B -Dtest='org/example/grader/**/*Test.java' -DfailIfNoSpecifiedTests=false test
```

## CH10 부트 채점 (`boot/`)

CH10 실전예제(스프링 부트 + Spring Data JPA 변환)는 **별도 저장소 `jp-boot-학번`** (템플릿 `jp-boot-template`)에서 채점한다.

- 기존 `jp-학번` 워크플로는 `.grader/week*/` 만 복사하므로 `boot/` 아래 테스트는 들어가지 않는다 (Hibernate 5 · javax · JDK 17 그대로)
- `jp-boot-template` 워크플로는 `.grader/boot/week*/` 만 복사한다 (Hibernate 7 · jakarta · JDK 21)
- 패키지는 `org.example.grader.week10` → 학생 `ShopApplication`(`org.example`) 아래라 `@SpringBootTest` 가 찾는다. 요약은 기존 `scripts/summarize.py` 그대로 (CH10 으로 표시)
- 학생 클래스를 import 하지 않는다 : 엔티티는 JPA 메타모델에서 이름으로, 필드는 타입으로 찾는다

| 문항 | 내용 |
|---|---|
| 1 | 엔티티 9개 등록 (Member · Order · OrderItem · Item · Album · Book · Movie · Delivery · Category) |
| 2 | Member · Order · Item 의 JpaRepository |
| 3 | 모든 @ManyToOne · @OneToOne 이 LAZY |
| 4 | Order 만 persist → OrderItem · Delivery 1건씩 저장 (cascade) |
| 5 | MemberRepository.findByName(String) 동작 |

검증(2026-11-26, 부트 4.2.0) : 정답 5/5 · 빈 템플릿 0/5 · EAGER·cascade 없음·Repository/쿼리 메서드 누락 1/5 · 배송만 cascade 시 4번 실패("주문상품 0건 · 배송 1건")

집계 : `python3 tools/현황보기.py daelim-spring-2026 jp-boot --deadline 2026-12-06`
