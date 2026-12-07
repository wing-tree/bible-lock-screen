# 공개 번역본 DB

`python3 tools/bibles/build.py [언어…]` 로 `app/assets/<이름>.db` 를 만든다. 원문은 `tools/bibles/src/`(저장소에 넣지 않음)에 받는다. eBible 은 파이썬 요청을 막으니 `curl -L -o tools/bibles/src/<파일> <url>` 로 받아 둔다.
KJV DB 를 틀로 복사해 글과 책 이름만 바꾸므로, 모든 번역본이 같은 절 id(KJV 장절)를 쓴다. 장절이 다른 원문은 글 길이로 KJV 칸에 짝짓는다. 어떻게 맞췄는지와 빈 절은 `report-<언어>.txt` 에 남긴다.

| 언어 | 파일 | 판본 | 원문 | 권리 |
|---|---|---|---|---|
| ja | JapaneseKougo | 口語訳 1954·1955 초판 | open-bibles `jpn-kougo.osis.xml` | 일본성서협회: 1955년 口語訳은 보호기간이 끝났다. 1975년 이후 고친 낱말은 권리가 남아 있으나 이 원문은 초판 문구다. 저작인격권 때문에 글을 고치지 않는다. |
| zh | ChineseUnionVersion1919 | 官話和合譯本 1919 | sda-church-app `assets/bible/cuv1919/hant`(위키문헌 1919 전사본과 대조) | 1919 원문은 공개. 1988 新標點和合本(eBible·open-bibles 판)은 권리가 있어 쓰지 않는다. |
| es | ReinaValera1909 | Reina-Valera 1909 | eBible `spaRV1909` | Dominio Público |
| pt | AlmeidaRevistaCorrigida1911 | Almeida Revista e Corrigida, Lisboa 1911 | open-bibles `por-arc1911.usfx.xml` | 1911 원문은 공개, 정리본 구조는 CC0 |
| ru | RussianSynodal | Синодальный перевод 1876 | eBible `russyn` | Public Domain |
| it | Riveduta | Riveduta (Luzzi) 1927 | eBible `ita1927` | Public Domain. 역자 1948년 사망 |
| vi | VietnameseCadman | Kinh Thánh, Cadman 1934 | open-bibles `vie-cadman.osis.xml`(대문자 부호는 eBible `vie1934` 로 되살림) | eBible: 신약 2019년·구약 2021년 Public Domain |
| nl | Statenvertaling | Statenvertaling 1637 | open-bibles `dut-statenvertaling.zefania.xml` | 1637 판본 |
| ar | ArabicVanDyck | Smith-Van Dyck 1865 | eBible `arb-vd` | Public Domain |
