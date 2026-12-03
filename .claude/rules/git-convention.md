# Git 컨벤션

모든 작업은 **이슈 → 브랜치 → 커밋 → PR** 순서로 한다. 이슈 없이 작업하거나 `main`·`develop`에 바로 커밋하지 않는다.

## 1. 브랜치

| 브랜치 | 용도 |
|---|---|
| `main` | 배포용. 직접 커밋 금지 |
| `develop` | 개발 통합. 모든 작업 브랜치는 여기서 만들고 여기로 PR |
| `{type}/#{이슈번호}` | 작업 브랜치 (예: `feat/#3`) |

## 2. 이슈

제목은 `[타입] 내용` 형식이다.

| 이슈 제목 | 브랜치 | 커밋 타입 | 쓰는 경우 |
|---|---|---|---|
| `[Feature] 로그인 구현` | `feat/#번호` | `feat` | 새 기능 |
| `[Fix] 로그인 응답 수정` | `fix/#번호` | `fix` | 기능 수정 |
| `[Bug] 세션 만료 안 됨` | `bug/#번호` | `fix` | 버그 해결 |
| `[Chore] Git 컨벤션 추가` | `chore/#번호` | `chore` | 설정, 의존성, 문서 등 기능 외 작업 |

- 이슈 본문에는 할 일 체크리스트와 관련 기능 ID(F-01 등)를 적는다

## 3. 작업 순서 (Claude가 따르는 절차)

1. 작업을 시작하기 전에 이슈를 만든다
   ```bash
   gh issue create --title "[Feature] 내용" --body "..."
   ```
2. 이슈 번호로 `develop`에서 브랜치를 만든다
   ```bash
   git switch develop && git pull
   git switch -c feat/#번호
   ```
3. 작업 후 커밋한다 (아래 커밋 규칙)
4. 브랜치를 푸시하고 `develop`으로 PR을 연다. PR 본문에 `close #번호`를 적어 이슈를 닫는다

## 4. 커밋

```
{type}: {내용} (#{이슈번호})
```

- 예: `feat: 세션 로그인·로그아웃 구현 (#3)`
- type은 영어 소문자(`feat`, `fix`, `chore`, `refactor`, `test`, `docs`), 내용은 한국어
- Claude 공동 작성자 표시(`Co-Authored-By: Claude`, `Generated with Claude Code`)를 커밋·PR에 넣지 않는다

## 5. PR

- 대상 브랜치: `develop`
- 제목: 이슈 제목과 같게 (`[Feature] 로그인 구현`)
- 본문: 작업 내용, 확인 방법, `close #번호`
