# 봄봄 — 개발 스펙 명세서

> **그림책으로 먼저 다녀오는 곳, 봄봄**

- 작성일: 2026-12-04
- 문서 버전: v1.1 (PRD v1.3, HTML 데모 반영)
- 관련 문서: `docs/PRD.md`, `CLAUDE.md`

이 문서는 PRD의 MVP(5장 Must)를 구현하는 기준이다. 모든 기능은 ID(F-01~F-07)와 완료 조건으로 검증하고, 구현 중 바뀐 내용은 8장 변경 이력에 기능 ID와 함께 남긴다.

---

## 0. 기술 스택과 배포

| 구분 | 선택 | 배포·제공 | 요금제 |
|---|---|---|---|
| 프런트엔드 | React (Vite) | **Vercel** — 화면 공개 | Hobby |
| 서버 | Spring Boot 4 + Spring Data JPA | **Render** — API 서버 실행 (Docker) | Free |
| DB | PostgreSQL | **Neon** — 데이터 저장 | Free |
| 문장 생성 AI | Groq API (텍스트) | 외부 API | Free |
| 장면 그림 AI | Cloudflare Workers AI — FLUX.2 klein 4B (참고 이미지 최대 4장 입력) | 외부 API (REST) | Free (하루 10,000 뉴런) |
| 읽어주기 | 브라우저 Web Speech API | 프런트엔드 | - |

### 배포 시 주의할 점

- **세션 쿠키:** 프런트(Vercel)와 서버(Render)의 도메인이 다르다. Vercel `rewrites`로 `/api/*` 요청을 Render로 넘겨 같은 도메인처럼 동작시키고, 쿠키·CORS 문제를 피한다
- **이미지 저장:** Render Free 인스턴스는 재시작하면 서버 디스크의 파일이 사라진다. 업로드 사진과 생성된 장면 그림은 모두 Neon DB의 `images` 테이블에 바이트로 저장한다
- **이미지 크기:** 업로드 사진은 프런트에서 긴 변 1024px, 1MB 이하로 줄여 올린다. 장면 그림은 768×768로 생성해 DB 용량과 뉴런 사용량을 줄인다
- **콜드 스타트:** Render Free는 15분간 요청이 없으면 잠들고, 다시 켜지는 데 1~2분이 걸린다. GitHub Actions(`keep-alive`)가 10분마다 `/api/health`를 불러 잠들지 않게 하고, Docker 이미지에서 jar 풀기·CDS·JIT 단계 낮추기로 시작 시간을 줄인다. 그래도 시연 영상 녹화 전에는 한 번 접속해 깨워 둔다
- **비밀 값:** `GROQ_API_KEY`, `CF_ACCOUNT_ID`, `CF_API_TOKEN`, DB 접속 정보는 Render 환경 변수로만 관리하고 저장소에 올리지 않는다
- **무료 사용량:** 장면 그림 1장(768×768, 참고 이미지 3장)은 약 100뉴런으로, 하루 약 100장(5쪽 이야기 약 20개)을 만들 수 있다. 테스트할 때 같은 이야기를 반복 생성하지 않도록 주의한다

---

## 1. 시스템 구성

```
[브라우저 · React]  ──/api/*──▶  [Vercel rewrites]  ──▶  [Spring Boot 서버 · Render]
   화면 S1~S6                                              ├─ 로그인 · 세션 인증
   읽어주기(Web Speech API)                                 ├─ ① 문장 생성: 프롬프트 조립 → Groq → 규칙 점검 → 저장
                                                           ├─ ② 장면 그림 생성(비동기): 장면 설명 + 캐릭터 설명
                                                           │     + 장소 사진 → Cloudflare Workers AI → 저장
                                                           └─ 저장 · 조회 → PostgreSQL · Neon
```

- 브라우저는 서버 API만 호출하고, 모든 AI 키와 DB 접속은 서버에만 둔다
- 이야기 생성은 **두 단계**로 나눈다. ① 문장을 먼저 만들어 바로 응답하고, ② 장면 그림은 서버가 비동기로 쪽마다 생성해 저장한다
- 프런트는 그림책 화면에서 `GET /api/stories/{storyId}`를 2초 간격으로 다시 불러, 그림이 완성된 쪽부터 채워 보여 준다

---

## 2. 화면 목록

데모 화면을 기준으로 한다. 로그인 후 모든 화면 위쪽에 공통 메뉴(봄봄 로고, 홈, 아이 프로필, 새 이야기, 로그아웃)가 있다. PC 웹 브라우저 화면을 기준으로 한다.

| ID | 화면 | 주요 요소 | 관련 기능 |
|---|---|---|---|
| S1 | 시작·로그인 | 봄봄 로고와 캐치프레이즈, 서비스 소개, 3단계 안내(아이 정보 입력 → 가는 곳 고르기 → 그림책 함께 보기), 이메일·비밀번호, 로그인 버튼, "처음이에요, 회원가입할게요" 버튼(MVP에서는 숨김, 8장 변경 이력), "아이 사진이나 실명 없이도 시작할 수 있어요" 안내 | F-01 |
| S2 | 홈 (아이의 책장) | 아이 프로필 카드(캐릭터, 이름, 나이, 좋아하는 것, 미리 알려 줄 것, 아이 정보 수정), 새 이야기 안내 카드, "OO이의 책장" 이야기 카드 목록(표지 그림, 제목, 날짜·동행자·쪽 수, 다녀왔는지 상태) | F-06 |
| S3 | 아이 프로필 | 부르는 이름, 나이, 성별, 좋아하는 것, 미리 알려 줄 것(8개 칩 복수 선택), 저장·취소. 오른쪽에 "그림책에 이렇게 나와요" 캐릭터 미리보기, 개인정보 안내 | F-02 |
| S4 | 새 이야기 | 가는 곳(치과·미용실·마트), 함께 가는 사람(엄마·아빠), 장소 이름, 어떤 일로 가나요?, 장소 사진(최대 3장), 장소에 대해 아는 것. 오른쪽에 반영 요약 패널(아이, 이번 상황, 미리 알려 줄 것, 견디는 방법, 지난번 기록), 생성 버튼, 처음이 말풍선 | F-03 |
| S5 | 그림책 보기 | 책장으로 돌아가기, 이야기 제목, "다녀왔어요, 기록하기" 버튼. 왼쪽 큰 장면 그림, 오른쪽 문장 카드(쪽 번호, 문장 유형, 문장, 처음이 한마디, 읽어주기·고치기·이 쪽 빼기, 이전·다음 쪽). 아래 쪽 썸네일 | F-04, F-07 |
| S6 | 다녀온 뒤 기록 | 왼쪽에 이야기 카드와 처음이 말풍선. 오른쪽에 다녀온 날, 오늘 어땠나요?(3단계), 잘한 점, 다음에 더 알려 줄 것, 기록 저장하기, 그림책으로 | F-05 |

- 로그인 후 첫 화면은 항상 S2. `GET /api/home` 응답의 `child`가 `null`이면(아이 프로필 없음) S2에 아이 등록 안내 카드와 "아이 등록하기" 버튼(→ S3)을 보여 준다
- 회원가입은 S1에서 같은 입력 칸을 가입 모드로 바꿔 처리한다 (별도 화면 없음). MVP 시연에서는 미루고 관리자 계정으로만 로그인한다

---

## 3. 데이터 모델 (PostgreSQL)

모든 데이터는 `users` 기준으로 분리된다. 다른 사용자의 아이·이야기·이미지는 조회할 수 없다.

| 테이블 | 컬럼 | 관계 |
|---|---|---|
| users | id, email (unique), password_hash, created_at | 1:N children, images |
| children | id, user_id, name, age, gender, likes (text), fears (jsonb 배열), character_desc (text), created_at, updated_at | 1:N stories |
| images | id, user_id, kind (UPLOAD / SCENE), content_type, data (bytea), created_at | - |
| stories | id, child_id, title, place_type, place_name, companion, reason, place_notes, upload_image_ids (jsonb 배열), text_status, visit_status, created_at | 1:N story_pages, 1:N visits |
| story_pages | id, story_id, page_no, text, sentence_type, guide_line, scene_type, scene_desc, image_id (nullable), image_status, edited (boolean) | - |
| visits | id, story_id, visited_on, feeling, went_well, hard_points, created_at | - |

### 코드 값

| 컬럼 | 값 |
|---|---|
| `gender` | BOY(남자아이), GIRL(여자아이) — 캐릭터 모습을 정하는 데만 사용 |
| `fears` | SOUND(큰 소리), WAITING(기다리기), TOUCH(낯선 사람 손길), LIGHT(밝은 불빛), SMELL(낯선 냄새), CROWD(사람 많은 곳), CHANGE(순서가 바뀌는 것), UNKNOWN(무슨 일이 일어날지 모름) |
| `place_type` | DENTIST(치과), HAIR(미용실), MART(마트) |
| `companion` | MOM(엄마), DAD(아빠) |
| `sentence_type` | DESCRIPTIVE(설명 문장), FEELING(마음 문장), HELP(도움 문장), PRAISE(칭찬 문장) |
| `scene_type` | ARRIVE, WAIT, CALLED, CHAIR, TOOL_SOUND, LIGHT, TOUCH, GOWN, WASH_DRY, CART, PICK, LINE_UP, PAY, CROWD, FINISH |
| `text_status` | GENERATING, DONE, FAILED |
| `image_status` | PENDING, DONE, FAILED |
| `visit_status` | NOT_VISITED(아직 안 갔어요), VISITED(다녀왔어요) |
| `feeling` | CALM(편안했어요), A_LITTLE_HARD(조금 힘들었어요), VERY_HARD(많이 힘들었어요) |

### 정해 둘 것

- **캐릭터 설명 (`character_desc`):** 프로필을 저장할 때 서버가 성별·나이로 영어 캐릭터 설명을 한 번 만들어 저장한다 (예: `a 7-year-old Korean boy, short brown hair, yellow t-shirt, navy pants`). 모든 장면 그림 생성에 같은 문장을 넣는다.
    - 남자아이(BOY): `a {나이}-year-old Korean boy, short brown hair, yellow t-shirt, navy pants`
    - 여자아이(GIRL): `a {나이}-year-old Korean girl, shoulder-length brown hair, pink t-shirt, navy pants`
    - 성별이나 나이를 수정하면 다시 만들어 저장한다
    - 프로필의 "그림책에 이렇게 나와요" 미리보기는 성별별로 미리 준비한 캐릭터 이미지를 쓴다
- **동행자 설명:** 서버 상수로 고정한다. 엄마 = `a Korean mother with long brown hair, orange top`, 아빠 = `a Korean father with short black hair, blue shirt`
- **이야기 제목:** 생성 시 `"{이름}이의 {장소} 가는 날"` 형식으로 서버가 만든다 (예: 서준이의 치과 가는 날). 이름 받침에 따라 '이'를 붙이거나 뺀다

---

## 4. API 명세

모든 API는 `/api` 아래에 있고, 회원가입·로그인 외에는 세션 인증이 필요하다. 인증이 없으면 401, 다른 사용자의 리소스를 요청하면 403을 반환한다.

| 기능 | 메서드 | 경로 | 하는 일 | 기능 ID |
|---|---|---|---|---|
| 회원가입·로그인 | POST | `/api/auth/signup` | 회원가입 | F-01 |
| | POST | `/api/auth/login` | 로그인 (세션 발급) | F-01 |
| | POST | `/api/auth/logout` | 로그아웃 (세션 만료) | F-01 |
| 아이 프로필 | POST | `/api/children` | 아이 등록 | F-02 |
| | PUT | `/api/children/{childId}` | 아이 정보 수정 | F-02 |
| 이야기 만들기 | POST | `/api/uploads` | 장소 사진 업로드 → `imageId` 반환 | F-03 |
| | POST | `/api/stories` | 이야기 생성 (문장 먼저 응답, 그림은 비동기 생성) | F-03 |
| 그림책 보기·수정 | GET | `/api/stories/{storyId}` | 이야기와 쪽 조회 (그림 진행 상태 포함) | F-04 |
| | PATCH | `/api/stories/{storyId}/pages/{pageNo}` | 문장 고치기 (텍스트만, 장면 그림은 변경 불가) | F-04 |
| | DELETE | `/api/stories/{storyId}/pages/{pageNo}` | 이 쪽 빼기 | F-04 |
| 다녀온 뒤 기록 | POST | `/api/stories/{storyId}/visits` | 방문 기록 저장 (이야기 상태 변경, 다음 생성 때 반영) | F-05 |
| 홈 | GET | `/api/home?childId={childId}` | 아이 프로필 + 이야기 목록(최신순) | F-06 |
| 이미지 | GET | `/api/images/{imageId}` | 장면 그림·업로드 사진 파일 조회 | F-03, F-04, F-06 |

**합계:** API 13개

> `GET /api/images/{imageId}`는 이번에 새로 추가했다. 그림을 조회 응답 안에 base64로 넣으면, 그림책 화면이 2초마다 다시 조회할 때 같은 그림을 매번 다시 받게 된다. 그림을 별도 주소로 분리하면 브라우저가 캐시할 수 있고, 홈의 표지와 쪽 썸네일에도 같은 주소를 재사용할 수 있다.

### 요청·응답 예시

**POST `/api/children`**

```json
// 요청
{
  "name": "서준",
  "age": 7,
  "gender": "BOY",
  "likes": "지하철, 공룡 책",
  "fears": ["SOUND", "WAITING"]
}
// 응답 201
{ "id": 1, "name": "서준", "age": 7, "gender": "BOY", "likes": "지하철, 공룡 책", "fears": ["SOUND", "WAITING"] }
```

**PUT `/api/children/{childId}`** — 요청은 POST와 같고, 응답은 `200`에 POST와 같은 형식이다.

**POST `/api/stories`** — 문장 생성까지 끝나면 응답한다. 그림은 `PENDING` 상태로 시작한다.

```json
// 요청
{
  "childId": 1,
  "placeType": "DENTIST",
  "companion": "MOM",
  "placeName": "하늘치과",
  "reason": "충치가 생겨서 치료받으러 가요",
  "uploadImageIds": [3, 4],
  "placeNotes": "대기실에 작은 TV가 있고, 진료실 문은 유리문이에요."
}
// 응답 201
{
  "id": 12,
  "title": "서준이의 치과 가는 날",
  "textStatus": "DONE",
  "pages": [
    {
      "pageNo": 3,
      "text": "서준이는 큰 의자에 앉아요. 의자가 천천히 뒤로 기울어요. 조금 놀라도 괜찮아요.",
      "sentenceType": "DESCRIPTIVE",
      "guideLine": "의자가 움직여도 괜찮아. 천천히 기울어.",
      "sceneType": "CHAIR",
      "imageStatus": "PENDING",
      "imageUrl": null
    }
  ]
}
```

**GET `/api/stories/{storyId}`** — 그림이 완성된 쪽은 `imageUrl`이 채워진다.

```json
{
  "id": 12,
  "title": "서준이의 치과 가는 날",
  "placeName": "하늘치과",
  "companion": "MOM",
  "visitStatus": "NOT_VISITED",
  "pages": [
    { "pageNo": 1, "text": "오늘 서준이는 엄마랑 하늘치과에 가요.", "sentenceType": "DESCRIPTIVE", "guideLine": "내가 먼저 다녀왔어. 같이 볼까?", "sceneType": "ARRIVE", "imageStatus": "DONE", "imageUrl": "/api/images/31" },
    { "pageNo": 2, "text": "대기실에서 지하철 책을 보며 기다려요.", "sentenceType": "HELP", "guideLine": "기다리는 동안 책을 보면 금방이야.", "sceneType": "WAIT", "imageStatus": "PENDING", "imageUrl": null }
  ]
}
```

**PATCH `/api/stories/{storyId}/pages/{pageNo}`**

```json
// 요청
{ "text": "서준이는 큰 의자에 앉아요. 의자가 천천히 눕듯이 기울어요." }
// 응답 200
{ "pageNo": 3, "text": "서준이는 큰 의자에 앉아요. 의자가 천천히 눕듯이 기울어요.", "edited": true }
```

**POST `/api/stories/{storyId}/visits`**

```json
// 요청
{
  "visitedOn": "2026-12-05",
  "feeling": "A_LITTLE_HARD",
  "wentWell": "대기실에서 지하철 책을 보며 잘 기다렸어요.",
  "hardPoints": "드릴 소리가 났을 때 귀를 막고 울먹였어요."
}
// 응답 201
{ "id": 5, "storyVisitStatus": "VISITED" }
```

**GET `/api/home`** (`childId` 생략 시 첫 번째 아이 기준)

| 상황 | 응답 |
|---|---|
| 아이가 있음 | `200`, `child`와 `stories` |
| 로그인했지만 아이가 아직 없음 (가입 직후) | `200`, `{ "child": null, "stories": [] }` — 에러가 아닌 정상 상태 |
| `childId`를 지정했는데 그 아이가 없음 | `404`, `CHILD_NOT_FOUND` |
| `childId`가 다른 사용자의 아이 | `403`, `FORBIDDEN` |
| 로그인하지 않음 | `401`, `AUTH_REQUIRED` |

아이가 있을 때:

```json
{
  "child": { "id": 1, "name": "서준", "age": 7, "gender": "BOY", "likes": "지하철, 공룡 책", "fears": ["SOUND", "WAITING"] },
  "stories": [
    {
      "id": 12,
      "title": "서준이의 치과 가는 날",
      "placeType": "DENTIST",
      "companion": "MOM",
      "createdAt": "2026-12-03",
      "pageCount": 5,
      "visitStatus": "NOT_VISITED",
      "coverImageUrl": "/api/images/31"
    }
  ]
}
```

아이가 아직 없을 때:

```json
{ "child": null, "stories": [] }
```

---

## 5. 기능별 스펙

완료 조건은 배포 URL에서 직접 확인하고 체크한다. 체크한 항목은 시연 영상에서 그대로 보여 준다.

> 지금 `[x]`는 배포 URL에서 확인한 기록(작업 기록·PR 본문)이 남아 있는 항목만이다. 테스트로만 확인했거나 기록이 없는 항목은 비워 두고, 시연 시나리오(7장)대로 확인하면서 채운다.

### F-01 회원가입·로그인·로그아웃 (Must) — S1

- 입력: 이메일, 비밀번호(8자 이상)
- 동작: 가입 시 비밀번호를 BCrypt 해시로 저장. 로그인 성공 시 세션 발급 후 S2로 이동 (아이 프로필이 없어도 S2). 로그아웃 시 세션 만료 후 S1로 이동

- [ ] 이미 가입된 이메일이면 "이미 사용 중인 이메일이에요" 표시
- [x] 비밀번호가 틀리면 로그인되지 않고 오류 문구 표시
- [ ] DB에 비밀번호 원문이 저장되지 않음
- [x] 로그인하지 않고 `/api/home`을 호출하면 401
- [ ] 로그아웃 후 뒤로 가기를 해도 홈 데이터가 보이지 않음

### F-02 아이 프로필 (Must) — S3

- 입력: 부르는 이름(필수, 10자 이내), 나이(필수, 1~18), 성별(필수), 좋아하는 것(선택, 50자 이내), 미리 알려 줄 것(fears 칩 복수 선택, 1개 이상)
- 동작: 저장 시 서버가 `character_desc`를 만들어 함께 저장. 저장 후 S2로 이동. 오른쪽 미리보기는 고른 성별에 맞는 캐릭터 이미지와 "OO이가 주인공이에요" 문구를 즉시 바꿔 보여 줌

- [ ] 이름·나이·성별·미리 알려 줄 것 중 하나라도 비어 있으면 저장 버튼 비활성화
- [ ] 성별을 바꾸면 미리보기 캐릭터가 바로 바뀜
- [ ] 이미 아이가 1명 있는 계정으로 등록을 다시 요청하면 409
- [ ] 수정한 내용이 새로고침 후에도 유지됨 (DB 저장)
- [ ] 화면 어디에도 아이 사진·실명·진단명 입력란이 없음

### F-03 이야기 만들기 (Must) ★ 핵심 — S4

- 입력: 가는 곳(필수), 함께 가는 사람(필수), 장소 이름(선택, 20자 이내), 어떤 일로 가나요?(필수, 50자 이내), 장소 사진(선택, 최대 3장), 장소에 대해 아는 것(선택, 200자 이내)
- 자동 반영: 미리 알려 줄 것 = 프로필의 fears, 견디는 방법 = 프로필의 likes, 지난번 기록 = 같은 `place_type` 이야기의 최근 방문 기록 3개. 오른쪽 요약 패널에 이 값을 그대로 보여 준다
- 동작:
    1. 사진은 프런트에서 줄여 `POST /api/uploads`로 먼저 올리고 `imageId`를 받음
    2. `POST /api/stories` → 서버가 6장 규칙대로 문장 프롬프트를 조립해 Groq 호출 → JSON 파싱 → 규칙 점검 → 통과하면 `stories`, `story_pages` 저장(`image_status=PENDING`) → 응답
    3. 응답을 받은 프런트는 S5로 이동. 서버는 비동기로 장면 그림을 생성한다
        - 1쪽 그림을 먼저 생성 (참고 이미지: 업로드 사진 최대 3장)
        - 나머지 쪽은 병렬로 생성 (참고 이미지: 1쪽 그림 + 업로드 사진 최대 3장 → 캐릭터 일관성 유지)
        - 생성된 그림은 `images`(kind=SCENE)에 저장하고 해당 쪽을 `image_status=DONE`으로 변경
    4. 그림 생성이 실패하면 1회 재시도, 그래도 실패하면 `FAILED`로 두고 화면에는 기본 일러스트(`drawing.jpg`)를 보여 줌

- [ ] 가는 곳, 함께 가는 사람, 어떤 일로 가나요? 중 하나라도 비어 있으면 생성 버튼 비활성화
- [ ] 요약 패널에 프로필의 미리 알려 줄 것·좋아하는 것과 지난번 기록이 표시됨 (기록이 없으면 지난번 기록 칸 숨김)
- [ ] 생성 중에는 로딩 문구가 보이고 버튼을 다시 누를 수 없음
- [ ] 생성 버튼부터 S5에 문장이 보이기까지 30초 이내
- [ ] 모든 쪽의 그림이 채워지기까지 1분 내외
- [ ] 결과는 5~8쪽, 각 쪽은 1~3문장이며 문장당 40자 이하
- [ ] 아이 이름이 2개 쪽 이상에 등장하고, 동행자(엄마·아빠)가 문장과 그림에 등장
- [ ] 프로필의 미리 알려 줄 것 중 이번 장소와 관련된 것마다 관련 쪽이 1개 이상 있음 (예: 치과 + SOUND → TOOL_SOUND 장면)
- [ ] "어떤 일로 가나요?"의 내용이 중심 장면으로 들어감 (예: 충치 치료 → 진료 장면)
- [ ] 금지 표현(6장) 0개, 마지막 쪽은 FINISH 장면
- [ ] 모든 쪽의 주인공·동행자가 같은 인물로 보임 (팀원 2명이 각각 확인)
- [ ] 장소 사진을 올린 이야기와 올리지 않은 이야기를 비교했을 때, 올린 쪽의 장면이 사진 속 장소와 비슷한 색·구조로 그려짐
- [ ] 문장 생성이 2번 연속 실패하면 이야기를 저장하지 않고 `502 AI_TEXT_FAILED`, "다시 만들기" 버튼 표시

### F-04 그림책 보기·수정 (Must) — S5

- 동작: 한 화면에 한 쪽. 왼쪽은 장면 그림, 오른쪽은 문장 카드(쪽 번호, 문장 유형 배지, 문장, 처음이 한마디). 이전·다음 쪽 버튼과 아래 썸네일 클릭으로 이동. "고치기"를 누르면 문장 칸이 편집 상태로 바뀌고 저장 시 PATCH 호출. "이 쪽 빼기"는 확인 후 DELETE 호출
- 수정 범위: 부모가 고칠 수 있는 것은 **본문 문장(text)뿐**이다. 장면 그림, 처음이 한마디, 문장 유형, 장면 종류는 생성된 그대로 두고 변경하거나 다시 그릴 수 없다. PATCH 요청에 `text` 외의 필드가 오면 무시한다
- 그림 진행: `image_status=PENDING`인 쪽이 하나라도 있으면 2초 간격으로 `GET /api/stories/{storyId}`를 다시 호출. 그림 자리에는 붓을 흔드는 처음이와 "그림을 그리는 중이에요" 표시. 모든 쪽이 DONE 또는 FAILED가 되면 다시 호출하지 않음

- [ ] 쪽 번호(예: 3 / 5쪽)와 문장 유형 배지가 항상 보임
- [ ] 그림이 완성되는 대로 해당 쪽과 썸네일에 채워짐 (새로고침 없이)
- [ ] 고친 문장은 새로고침 후에도 유지되고 `edited=true`로 저장
- [ ] 문장을 고쳐도 해당 쪽의 장면 그림은 그대로 유지되고, 화면 어디에도 그림을 바꾸거나 다시 그리는 버튼이 없음
- [ ] 쪽을 빼면 뒤 쪽 번호가 당겨짐, 마지막 1쪽은 뺄 수 없음 (400)
- [ ] 문장 글자 크기는 32px 이상
- [ ] "다녀왔어요, 기록하기"를 누르면 S6로 이동

### F-05 다녀온 뒤 기록과 반영 (Must) ★ 차별점 — S6

- 입력: 다녀온 날(기본 오늘), 오늘 어땠나요?(필수, 3단계), 잘한 점(선택, 200자 이내), 다음에 더 알려 줄 것(선택, 200자 이내)
- 동작: `visits`에 저장하고 해당 이야기의 `visit_status`를 VISITED로 변경. 같은 아이가 같은 장소 종류로 다음 F-03을 호출하면 최근 기록 3개를 프롬프트에 포함
- 반영 규칙:
    - 다음에 더 알려 줄 것 → 해당 장면을 앞쪽에서 미리, 더 자세히 설명
    - 잘한 점 → 칭찬 문장(PRAISE)으로 활용
    - 많이 힘들었어요 → 힘들었던 장면을 2개 쪽 이상에 걸쳐 천천히 설명

- [ ] 기록 후 S2의 해당 이야기 카드 상태가 "아직 안 갔어요"에서 "다녀왔어요"로 바뀜
- [ ] "드릴 소리가 났을 때 울먹였어요"를 기록한 뒤 치과 이야기를 새로 만들면, 소리 장면이 기존보다 앞쪽에 나오고 설명이 늘어남
- [ ] 잘한 점을 남기면 다음 이야기에 칭찬 문장이 1개 이상 포함됨
- [ ] 기록이 없는 아이는 기록 없이 정상 생성
- [ ] "그림책으로"를 누르면 저장하지 않고 S5로 돌아감

### F-06 홈 (아이의 책장) (Must) — S2

- 동작: 왼쪽에 아이 프로필 카드와 새 이야기 안내 카드, 오른쪽에 "OO이의 책장" 이야기 카드를 최신순으로 표시. 카드에는 표지(1쪽 그림), 제목, 만든 날짜·동행자·쪽 수, 다녀왔는지 상태. 카드를 누르면 S5로 이동. 아이 프로필이 없으면 프로필 카드 자리에 아이 등록 안내와 "아이 등록하기" 버튼(→ S3)을 보여 준다

- [ ] 다른 계정으로 로그인하면 내 아이·이야기가 보이지 않음
- [ ] 가입 직후(아이 없음) `/api/home`이 `200`과 `child: null`을 주고, 화면은 S2에 머물며 아이 등록 안내를 보여 줌. "아이 등록하기"를 누르면 S3으로 이동
- [ ] 존재하지 않는 `childId`로 요청하면 `404 CHILD_NOT_FOUND`
- [ ] 이야기가 없으면 "처음 가는 곳을 알려 주면 그림책을 만들어 드려요" 빈 상태 표시
- [ ] 1쪽 그림이 아직 없으면 장소 종류별 기본 표지를 보여 줌

### F-07 읽어주기 (Must) — S5

- 동작: "읽어주기"를 누르면 Web Speech API(`speechSynthesis`, `lang="ko-KR"`, 속도 0.9)로 현재 쪽 문장을 읽음. 브라우저의 한국어 음성 중 더 자연스러운 음성(Edge Natural, Chrome Google 음성 등)을 먼저 고름. 한 쪽을 다 읽으면 1초 쉬고 다음 쪽으로 넘겨 이어 읽고, 마지막 쪽을 다 읽으면 멈춤. 읽는 중에 다시 누르거나, 직접 쪽을 넘기거나, 고치기·이 쪽 빼기를 누르면 멈춤. 처음이 한마디는 읽지 않음 (본문만)

- [ ] 읽어주기를 누르면 한국어 음성으로 현재 쪽 문장을 읽음
- [ ] 한 쪽을 다 읽으면 다음 쪽으로 넘어가 이어 읽고, 마지막 쪽에서 멈춤
- [ ] 읽는 중에 다시 누르거나 직접 쪽을 넘기면 읽기가 멈춤
- [ ] 한국어 음성이 없는 브라우저에서는 버튼을 비활성화하고 안내 문구를 보여 줌

---

## 6. AI 생성 스펙

### 6-1. 문장 생성 (Groq)

LLM에서는 정해진 JSON만 받고, 서버가 규칙으로 점검한 뒤에만 저장한다. 모델이 원칙을 어겨도 사용자에게는 점검을 통과한 결과만 보인다.

**프롬프트 구성**

1. **시스템:** 역할(발달장애 아동용 방문 예습 그림책 작가), PRD 6장 문장 원칙, 금지 표현, 문장 유형 4가지 설명, 처음이 한마디 규칙, 출력 JSON 스키마, 한국어만 사용. `scene_desc`는 이미지 AI용으로 영어로 작성
2. **장소별 기본 순서 (서버 상수):** PRD 5장 '지원 장소' 표의 순서. 5~8쪽 안에서 이번 상황과 미리 알려 줄 것에 맞는 장면을 고르도록 지시
3. **사용자:** 아이 이름·나이·좋아하는 것·미리 알려 줄 것, 장소 종류·이름, 동행자, 어떤 일로 가는지, 장소에 대해 아는 것, 최근 방문 기록 3개(오늘 어땠나요·잘한 점·다음에 더 알려 줄 것)

**출력 스키마**

```json
{
  "pages": [
    {
      "text": "기다리는 동안 지하철 책을 볼 수 있어요.",
      "sentenceType": "HELP",
      "guideLine": "기다리는 동안 책을 보면 금방이야.",
      "sceneType": "WAIT",
      "sceneDesc": "the child sits on a waiting room sofa reading a subway picture book, the mother sits next to the child, small TV on the wall"
    }
  ]
}
```

**서버 규칙 점검 (불통과 시 1회 재생성)**

| 규칙 | 기준 |
|---|---|
| 쪽 수 | 5~8 |
| 문장 길이 | 쪽당 1~3문장, 문장당 40자 이하 |
| 처음이 한마디 | 쪽마다 1문장, 30자 이하 |
| 아이 이름 | 2개 쪽 이상 포함 |
| 동행자 | 1개 쪽 이상 문장에 등장 |
| 미리 알려 줄 것 | 장소와 관련된 fear마다 매핑된 sceneType 1개 이상 (SOUND→TOOL_SOUND, WAITING→WAIT·LINE_UP, LIGHT→LIGHT, TOUCH→TOUCH, CROWD→CROWD 등) |
| 금지 표현 | "안 아파", "무서워", "울면 안 돼", "해야 해", "주사" 등 목록 미포함 (문장·처음이 한마디 모두) |
| 마무리 | 마지막 쪽 sceneType = FINISH |
| 코드 값 | sentenceType, sceneType은 정의된 값만 허용 |

### 6-2. 장면 그림 생성 (Cloudflare Workers AI)

- 모델: `@cf/black-forest-labs/flux-2-klein-4b` (그림 품질이 부족하면 `flux-2-klein-9b`로 교체 검토, 뉴런 사용량 증가)
- 호출: `POST https://api.cloudflare.com/client/v4/accounts/{CF_ACCOUNT_ID}/ai/run/@cf/black-forest-labs/flux-2-klein-4b` (multipart: `prompt`, `input_image_0~3`, 크기 768×768)
- 프롬프트 조립 (쪽마다):

```
[장면] {story_pages.scene_desc}  ← 맨 앞에 두어 그 쪽 문장 내용을 가장 크게 반영
[주인공] The child: {children.character_desc}, calm and relaxed expression.
[직원] (직원이 일하는 장면에만, 이때 [동행자]는 넣지 않음) The {dentist|hairdresser|cashier}: {장소·동행자별 직원 고정 설명}.
The {staff} is the only adult in the picture and is the one doing the work; no mother, no father and no
other parent in this picture.
[동행자] (직원이 일하는 장면이 아니고 scene_desc에 mother/father가 나오는 쪽에만) The {mother|father}: {엄마 또는 아빠 고정 설명}.
Draw exactly one {mother|father} in the picture. The {mother|father} is the child's parent, not a staff
member: no uniform, no gown, no tools, and does not treat, cut hair or work at the counter.
[장소 참고] (업로드 사진이 있을 때) match the colors, furniture layout and atmosphere of the reference
place photos, do not draw any real people from the photos
[일관성] (2쪽 이후) use the first reference image only to keep the same faces, hair, clothes and drawing
style; do not copy its composition or background, and draw only the people described for this scene
[고정 스타일] flat 2D cartoon illustration in a simple children's picture book style, not a photo,
thick clean dark outlines, flat soft colors with very little shading, simple round faces with dot eyes
and rosy cheeks, few details, simple background, crayon texture, calm and friendly mood, no scary elements
[글자 금지] wordless illustration: no speech bubbles, no thought bubbles, no captions, no letters, no text anywhere in the picture
```

- 동행자는 보호자 역할만 한다. 문장 생성(6-1)에서 치료·머리 자르기·계산은 직원이 하는 것으로 쓰고, 직원은 동행자와 성별·생김새·옷이 다르게 적는다 (아빠와 가면 여자 직원, 엄마와 가면 남자 직원)
- 직원이 일하는 장면(치과: CHAIR·TOOL_SOUND·LIGHT·TOUCH, 미용실: CHAIR·GOWN·TOOL_SOUND·TOUCH·WASH_DRY, 마트: PAY)에는 동행자를 그리지 않는다. 어른이 둘이면 그림 AI가 보호자에게 가위·기구를 쥐여 주는 일이 생기기 때문이다
    - 문장 생성(6-1)에서 이 장면의 `scene_desc`에는 동행자를 쓰지 않고 직원을 반드시 적게 한다
    - 그래도 `scene_desc`에 동행자가 나오면 서버가 그 부분("the father and", "while the father ...", "the father ... while" 앞부분)을 지우고, 지울 수 없는 문장은 뺀다
    - 동행자 설명 대신 [직원] 줄을 넣는다. 직원 생김새는 `prompts/scene-staff-desc.txt`에 장소·동행자별로 고정 (아빠와 가면 여자 직원, 엄마와 가면 남자 직원)
    - 1쪽 그림도 참고로 넣지 않는다 (1쪽의 보호자 얼굴이 직원에게 옮겨 가지 않게)
- 동행자는 모든 쪽에 나오지 않아도 된다. 문장 생성(6-1)에서 `scene_desc`에 동행자가 그 장면에 있을 때만 "the mother"/"the father"를 한 번 쓰게 하고, 그림 프롬프트는 그 단어가 있을 때만 동행자 설명을 붙인다

- 참고 이미지 순서: `input_image_0` = 1쪽 그림(2쪽 이후, **동행자를 그리는 쪽에만**), 나머지 = 업로드 사진 (총 4장 이하). 동행자가 없는 쪽에 1쪽 그림을 넣으면 1쪽의 엄마·아빠 얼굴이 치과 의사·미용사에게 옮겨 가므로 넣지 않는다
- 비동기 처리: Spring `@Async` + 스레드 풀(동시 4개). 각 쪽의 결과를 받는 즉시 저장하고 상태를 바꾼다
- 모델 이름·이미지 크기·스타일 문장은 설정 파일로 분리한다
- 프롬프트와 응답 원문(그림은 저장 여부만)은 개발 중 로그로 남겨 회고·스터디 문서의 근거로 사용한다

---

## 7. 배포·검증

배포 환경에서 5장의 완료 조건을 모두 다시 확인해야 완료로 본다.

### 배포 체크리스트

- [x] Neon에 DB 생성, Render 환경 변수에 접속 정보 등록
- [x] Render에 Spring Boot 서버 배포, 헬스 체크 응답 확인
- [x] Vercel `rewrites`로 `/api/*` → Render 연결, 프런트에서 로그인까지 성공
- [x] Groq·Cloudflare 키는 Render 환경 변수로만 설정
- [ ] 업로드 사진과 장면 그림이 서버 재시작 후에도 보임 (DB 저장 확인)
- [ ] 평가용 테스트 계정 생성, 샘플 아이 프로필과 그림까지 완성된 이야기 1개 미리 등록
- [ ] PC 웹 브라우저(Chrome)에서 S1~S6 전체 흐름 동작

### 시연 시나리오 (영상용)

1. 녹화 전 서버를 한 번 깨워 둠 (Render 콜드 스타트 대비)
2. 테스트 계정 로그인 → 홈에서 서준이 프로필과 책장 확인 (F-01, F-06)
3. 새 이야기: 치과 + 엄마 + 하늘치과 + 충치 치료 + 사진 2장 → 문장이 먼저 나오고 그림이 차례로 채워지는 모습 (F-03)
4. 3쪽에서 문장 하나 고치기, 읽어주기 (F-04, F-07)
5. "다녀왔어요, 기록하기" → 드릴 소리 기록 → 홈 상태가 '다녀왔어요'로 바뀜 → 치과 이야기 다시 생성 → 소리 장면이 앞쪽에 더 자세히 나오는지 확인 (F-05)

---

## 8. 변경 이력

| 날짜 | 기능 | 변경 내용 | 이유 |
|---|---|---|---|
| 2026-12-03 | 전체 | 스펙 v1.0 작성, 서비스명 '봄봄' 확정 | - |
| 2026-12-03 | F-02 | 아이 1명 기준으로 시작하되 API는 `childId` 기준 유지 | 구현 범위 축소, 이후 확장 대비 |
| 2026-12-03 | 0장 | 배포를 Vercel·Render·Neon으로 확정, DB를 PostgreSQL로 변경 | 수업 실습 환경과 무료 요금제 |
| 2026-12-03 | F-03 | 사진을 서버 디스크 대신 DB(bytea)에 저장 | Render Free는 재시작 시 디스크 파일이 사라짐 |
| 2026-12-04 | F-03 | 장면 그림 AI 생성 추가 (Cloudflare Workers AI FLUX.2 klein), 장소 사진을 참고 이미지로 사용 | 데모·PRD 반영. Groq는 텍스트 전용이라 무료 이미지 모델을 별도 선택 |
| 2026-12-04 | F-03 | 문장을 먼저 응답하고 그림은 비동기 생성, 프런트는 2초 간격 조회 | 그림 생성 시간 동안 빈 화면을 줄이기 위함 |
| 2026-12-04 | F-07 | 인쇄·PDF 제외, 읽어주기를 Must로 변경 | PRD v1.3 |
| 2026-12-04 | 3장 | 장소를 치과·미용실·마트로 변경 | PRD v1.3 |
| 2026-12-04 | F-02 | 프로필에 성별·좋아하는 것 추가, 캐릭터 설명 자동 생성 | 데모 반영, 장면 캐릭터 일관성 |
| 2026-12-04 | F-03 | 입력에 함께 가는 사람·가는 이유·장소에 대해 아는 것 추가, 걱정 포인트는 프로필에서 자동 반영 | 데모 반영 |
| 2026-12-04 | F-04 | 쪽에 문장 유형·처음이 한마디 추가, 쪽 수 5~8쪽으로 변경 | 데모 반영 |
| 2026-12-04 | F-05 | 기록 입력을 '오늘 어땠나요?' 3단계 + 자유 입력으로 변경, 이야기 방문 상태 추가 | 데모 반영 |
| 2026-12-04 | 4장 | `GET /api/images/{imageId}` 추가 (API 12개 → 13개) | 그림을 조회 응답에 넣으면 반복 조회 때 매번 다시 받게 됨. 별도 주소로 분리해 캐시·재사용 |
| 2026-12-04 | F-04 | 그림책 수정은 본문 문장(텍스트)만 가능, 장면 그림·처음이 한마디는 변경 불가. 장면 다시 그리기 제외 | 수정 범위를 단순하게 유지 |
| 2026-12-04 | F-06 | 아이가 없을 때 `/api/home`은 `200`과 `child: null`을 반환, 지정한 `childId`가 없을 때만 `404` | 가입 직후 아이가 없는 것은 정상 상태이므로 에러로 다루지 않음 |
| 2026-12-04 | F-03 | 규칙 점검의 힘들어하는 것 → 장면 매핑을 장소별로 확정 (치과: SOUND→TOOL_SOUND, WAITING→WAIT, LIGHT→LIGHT, TOUCH→TOUCH / 미용실: SOUND→TOOL_SOUND·WASH_DRY, WAITING→WAIT, TOUCH→TOUCH·GOWN·WASH_DRY / 마트: WAITING→LINE_UP, CROWD→CROWD). 그 밖의 조합은 장소와 관련 없는 것으로 보고 점검하지 않음. 금지 표현 목록은 `prompts/forbidden-phrases.txt` | 6-1의 매핑이 예시(등)로만 적혀 있어 PRD 5장 장소별 걱정 포인트 기준으로 정함 |
| 2026-12-04 | F-02 | 여자아이 `character_desc` 문구를 `a {나이}-year-old Korean girl, shoulder-length brown hair, pink t-shirt, navy pants`로 정함. `PUT /api/children/{childId}` 응답은 POST와 같은 형태로 `200` | 스펙에 남자아이 예시와 POST 응답만 있었음 |
| 2026-12-04 | F-02 | fears 중복은 보낸 순서를 유지하며 하나만 저장, 이름·좋아하는 것은 앞뒤 공백을 지우고 저장(지운 뒤 빈 좋아하는 것은 `null`) | 입력값 정리 |
| 2026-12-04 | F-02 | 계정당 아이 1명 제한은 DB 제약 없이 서버에서 사용자 행을 잠근 뒤 확인 | DB는 1:N 유지, 동시 등록 방지 |
| 2026-12-04 | F-04 | `DELETE /api/stories/{storyId}/pages/{pageNo}` 응답은 `200`에 쪽을 뺀 뒤의 이야기 전체(`GET /api/stories/{storyId}`와 같은 형식). PATCH `text`는 필수(공백만이면 400 `VALIDATION_FAILED`), 앞뒤 공백을 지우고 저장, 길이 제한 없음(컬럼 TEXT). 지운 쪽의 장면 그림(images 행)은 지우지 않음 | 스펙에 DELETE 응답·PATCH 입력 조건이 없었음. 번호가 당겨진 결과를 프런트가 바로 그릴 수 있게 함 |
| 2026-12-04 | F-06 | `GET /api/home`: `childId` 생략 시 "첫 번째 아이"는 계정의 아이 중 `id`가 가장 작은 아이. 이야기 최신순은 `created_at` 내림차순, 같으면 `id` 내림차순. `createdAt`은 `Asia/Seoul` 기준 날짜(`YYYY-MM-DD`). `pageCount`는 현재 남은 쪽 수. `coverImageUrl`은 현재 1쪽(`page_no=1`, 쪽을 빼면 당겨진 새 1쪽)의 그림이 `DONE`이고 `image_id`가 있을 때만 `/api/images/{id}`, 아니면 `null`. `childId` 형식 오류는 400 `VALIDATION_FAILED` | 스펙에 첫 번째 아이·정렬 동점·표지 조건이 정해져 있지 않았음 |
| 2026-12-04 | F-03 | 문장 생성이 재생성 후에도 실패하면 이야기를 저장하지 않고 `502 AI_TEXT_FAILED`만 응답 (`text_status=FAILED` 행을 남기지 않음). 저장되는 이야기는 항상 `DONE` | 실패한 빈 이야기가 홈 책장에 쌓이지 않게 함. 프런트는 `AI_TEXT_FAILED`를 받으면 "다시 만들기"를 보여 줌 |
| 2026-12-04 | F-03 | 문장 생성 모델 기본값 `openai/gpt-oss-120b` (Groq, JSON 모드). `GROQ_MODEL` 환경 변수로 바꿀 수 있음 | 스펙에 모델이 정해져 있지 않음. 한국어 품질을 보고 교체 |
| 2026-12-04 | F-01, F-06 | 로그인 후 첫 화면을 항상 S2로 변경. 아이가 없으면 S3으로 바로 보내지 않고 S2에 아이 등록 안내와 "아이 등록하기" 버튼을 보여 줌. API는 바뀌지 않음 | 로그인 후 홈을 거치지 않고 프로필 화면으로 바로 가면 홈이 없는 것처럼 보여 어색함 |
| 2026-12-04 | F-03 | 장면 그림 참고 이미지(업로드 사진, 1쪽 그림)를 긴 변 500px 이하 JPEG로 줄여서 보냄. Cloudflare 실패 로그에 HTTP 상태와 오류 메시지를 남김 | FLUX.2 klein은 입력 이미지가 512x512보다 작아야 해서, 원본 사진을 그대로 보내면 400으로 모든 쪽의 그림이 실패함 (#37) |
| 2026-12-04 | F-03 | Cloudflare 요청 주소에서 모델 이름의 `/`를 인코딩하지 않고 경로 그대로 붙임 | URI 템플릿 변수로 넣으면 `%2F`로 바뀌어 Cloudflare가 400 "No route for that URI"를 주고 모든 장면 그림이 실패함 (#40) |
| 2026-12-04 | F-03 | 장면 그림 프롬프트: 장면 설명을 맨 앞에, 동행자 설명은 장면에 동행자가 있는 쪽에만 붙이고 "한 명만" 명시, 1쪽 참고 그림은 동행자가 나오는 쪽에만 넣고 생김새·그림체에만 사용, 다른 어른은 동행자와 다른 생김새로 적기, 말풍선·글자 금지 추가. 문장 프롬프트의 sceneDesc 규칙도 같은 기준으로 변경 | 그림이 문장과 맞지 않고, 엄마가 두 명 그려지거나 보호자가 모든 쪽에 고정으로 나오고, 말풍선이 생김 (#43) |
| 2026-12-04 | F-03 | S4 화면 요소에서 "30초에서 1분쯤 걸려요" 안내 삭제. 생성 중에는 단계별 안내가 바뀌는 로딩 화면만 보여 줌. 성능 완료 조건(문장 30초 이내, 그림 1분 내외)은 그대로 | 실제 걸리는 시간이 매번 달라 안내한 시간과 어긋나고, 로딩 화면이 진행 상황을 알려 주므로 시간 안내가 필요 없음 |
| 2026-12-04 | F-02·F-03·F-06 | 화면·문서의 "힘들어하는 것"을 "미리 알려 줄 것"으로 변경. 코드 값(`fears`)·DB 컬럼·AI 프롬프트 문장은 그대로 | 아이를 부정적으로 묘사하지 않고, 이 정보가 이야기에서 쓰이는 방식(미리 장면으로 알려 줌)과 맞추기 위해 |
| 2026-12-04 | F-03 | 장면 그림 고정 스타일을 더 단순한 그림책 그림체(굵은 선, 단색 면, 단순한 얼굴, 단순한 배경)로 변경. 동행자는 보호자 역할만 하고 치료·머리 자르기·계산은 직원이 하도록 문장·그림 프롬프트에 명시 | 그림이 복잡하다는 의견, 아빠가 치과 치료를 하는 그림이 나옴 |
| 2026-12-04 | F-05 | 다녀온 뒤 기록의 "힘들었던 점"을 "다음에 더 알려 줄 것"으로 변경. 코드 값(`hardPoints`)·DB 컬럼·AI 프롬프트 문장은 그대로 | 기록 문구를 아이를 부정적으로 묘사하지 않게 순화 |
| 2026-12-04 | F-03 | 직원이 일하는 장면(치과 진료·미용실 머리 자르기·마트 계산)에는 보호자를 그리지 않고 직원만 그림. 장면 설명의 보호자 부분을 서버가 지우고, 직원 생김새를 고정 문장으로 넣고, 1쪽 그림 참고도 넣지 않음 | 프롬프트로 지시해도 배포된 미용실 이야기에서 아빠가 머리를 자르는 그림이 나옴 (#53) |
| 2026-12-04 | F-01 | 회원가입(`POST /api/auth/signup`, S1 가입 모드)은 MVP 시연에서 미룸. 관리자 계정(배포는 환경 변수)으로만 로그인하고, S1의 회원가입 버튼은 숨김 | 이야기 생성·기록 흐름을 먼저 완성하기로 함. 회원가입은 남은 한계로 기록 |
| 2026-12-04 | F-03·F-04 | 그림 실패 시 장면 종류별 기본 그림 대신 기본 일러스트 1장(`drawing.jpg`)을 보여 줌. 그리는 중에는 붓을 흔드는 처음이와 "그림을 그리는 중이에요" 표시. 문장 생성 2번 실패 체크 항목을 #487 결정(저장하지 않고 502)에 맞춤 | CLAUDE.md 6장 기본 일러스트 규칙(1장)과 맞추고, 구현된 화면 문구로 정리 |
| 2026-12-04 | 0장 | 콜드 스타트 대응: 10분마다 헬스 체크를 부르는 GitHub Actions 추가, Docker 실행 단계에서 jar 풀기·CDS(시작 클래스 캐시)·`TieredStopAtLevel=1` 적용 | 무료 서버(CPU 0.15)가 깨어날 때 105~115초가 걸리고, 켜지다 멈춘 적도 있음 |
| 2026-12-04 | 0장·5장 | 서버를 Spring Boot 4로 표기(실제 4.2.0). 5장·7장 완료 조건은 배포 URL 확인 기록이 있는 항목만 체크 | 문서와 실제 버전이 달랐고, 완료 조건이 모두 비어 있어 확인한 것과 안 한 것을 구분할 수 없었음 |
| 2026-12-05 | F-03 | Groq가 429(사용량 초과)를 주면 `retry-after`만큼(없으면 3초, 최대 10초) 기다렸다 재시도. 실패 로그에 HTTP 상태를, 429일 때는 Groq 오류 메시지(300자까지)도 남김 | 1분 토큰 한도에 걸리면 바로 재시도해도 또 429가 나서 이야기 생성이 실패함 (#72) |
| 2026-12-05 | F-07 | 읽어주기: 더 자연스러운 한국어 음성을 먼저 고르고, 한 쪽을 다 읽으면 다음 쪽으로 넘겨 이어 읽음 (마지막 쪽에서 멈춤). 직접 쪽을 넘기면 멈추는 것은 그대로 | 기본으로 고른 음성이 딱딱하고, 쪽마다 버튼을 다시 눌러야 해서 아이와 함께 듣기 불편함 |
| 2026-12-05 | 문서 | S1 회원가입 버튼을 "MVP에서는 숨김"으로 표기, 6-1 출력 예시의 `sceneDesc`를 "the child"·"the mother" 규칙에 맞춤, "미리 알려 줄 것" 띄어쓰기 통일 | 화면과 문장 생성 규칙이 바뀐 뒤 예전 표현이 남아 있었음 |
