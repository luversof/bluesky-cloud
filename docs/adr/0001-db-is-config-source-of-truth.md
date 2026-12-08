# 설정 원본은 DB 다 (data.sql 재적재를 끈다)

지금까지 Config Server 는 기동할 때마다 `schema.sql` 로 `PROPERTIES` 를 DROP 하고 git 의 `data.sql` 로 다시 채웠다. 원본이 git 이고 DB 는 사본이었다. Config Admin 에서 설정을 편집하려면 편집이 재시작에 살아남아야 하므로, `spring.sql.init.mode=always` 를 끄고 DB 를 원본으로 삼는다. git 이력 대신 Config Admin 의 반영 이력이 변경 기록을 맡는다.

## Considered Options

- **git 원본 유지, UI 는 PR/커밋을 만든다**: 리뷰·이력이 공짜지만 미리보기·반영 흐름이 git 왕복에 묶이고 Config Admin 이 git 쓰기 권한을 가져야 한다.
- **git 원본 유지, UI 는 조회만**: 편집 요구를 충족하지 못한다.

## Consequences

- `data.sql` 은 더 이상 운영 값의 기준이 아니다. 남겨 두면 처음 구축(빈 DB)용 시드로만 쓴다.
- DB 백업이 곧 설정 백업이다.
