# android-px4-gcs — 세션 인수인계 문서

> 이 파일은 여러 맥북에서 Claude Code 세션을 이어가기 위한 **진행 상태 + 규칙** 문서다.
> Claude는 작업 단계가 끝날 때마다 이 파일을 갱신하고 커밋/푸시한다.

## 프로젝트

PX4 SITL 기반 Android GCS 4주 스터디. 계획서 원본: `GCS with PX4.md` (Notion export, 사용자 로컬 Downloads).

```
Android GCS → MAVSDK → MAVLink(UDP) → PX4 SITL → Simulated Drone
```

목적: "실제 시스템의 상태/통신(Telemetry, State, Command, Connection, Failure)을 다루는 개발이 재미있는가" 검증. 화면을 많이 만드는 게 목적이 아니다.

## 진행 규칙

- 사용자가 "Week N 시작"이라고 하면 **해당 Week 범위만** 진행한다. 다음 주차 선행 금지.
- 브랜치: default `main`, 주차별 `Week1`, `Week2`, ... (`main`에서 분기).
- 각 단계는 **성공을 확인한 뒤** 다음 단계로 넘어간다.
- Week 1은 Android 코드 작성 금지 (PX4/SITL/QGC/MAVLink 이해가 목표).
- 서드파티 Homebrew tap(PX4/px4, osx-cross/arm)은 사용하지 않는다 (사용자 미승인, SITL엔 불필요).
- **Phase 2** (12주, 계획서 `GCS with PX4 — Phase 2.md`, 레포 루트에 untracked로 둠): Android GCS + C++/Linux + 실제 PX4 FC 3트랙.
  - 브랜치 `phase2-week1`, `phase2-week2`, ... (`main`에서 분기, 주차 종료 시 main에 ff 머지)
  - 기능별 구현 계획을 먼저 제안하고, 한 번에 다 짜지 않는다. C++은 사용자가 완전 초보 → Kotlin과 비교해 설명하고 **사용자가 직접 작성**하게 한다
  - 테스트/실행으로 확인하지 않은 것은 완료로 기록하지 않는다. 주말 SITL/FC 검증 항목은 따로 정리
  - 문서는 `docs/`, C++ 도구는 `tools/cpp-link-monitor/` (계획서 9장)

## 로컬 환경 재현 (새 맥북에서)

PX4 소스는 이 레포 밖 `~/PX4-Autopilot`에 둔다.

```bash
# 1. 도구
brew install cmake ninja ccache python@3.12
brew install --cask qgroundcontrol

# 2. PX4 소스 (v1.18.0-rc1 — v1.17.0은 SIH 센서 멈춤 버그, 아래 Week 1 알려진 이슈 참고)
git clone --branch v1.18.0-rc1 --recursive --shallow-submodules --depth 1 \
  https://github.com/PX4/PX4-Autopilot.git ~/PX4-Autopilot

# 3. Python 의존성 (시스템 python 대신 venv)
cd ~/PX4-Autopilot
/opt/homebrew/bin/python3.12 -m venv .venv
.venv/bin/pip install -r Tools/setup/requirements.txt

# 4. 빌드 (약 2~3분)
export PATH="$PWD/.venv/bin:$PATH"; ulimit -S -n 2048
make px4_sitl
```

시뮬레이터: Gazebo 대신 **SIH**(PX4 내장 물리 시뮬레이터) — `make px4_sitl sihsim_quadx`.

검증된 환경: Apple Silicon(arm64), macOS 15.0, RAM 32GB / QGC 5.1.5 / PX4 v1.18.0-rc1 (Week 1은 v1.17.0) / Python 3.12.16 / cmake 4.4.4
Android: Android Studio JBR 21 (`JAVA_HOME="/Applications/Android Studio.app/Contents/jbr/Contents/Home"`), AGP 9.2.1, Gradle 9.4.1, MAVSDK Java/mavsdk-server 4.1.0, Hilt 2.59.2 + KSP 2.3.4 (버전은 사용자 프로덕트 Grider_Rider 기준)

### 장애 주입 (`tools/sitl_fault.sh`)

휴대폰이 아니라 **PX4 SITL(시뮬 드론) 쪽**에 장애를 넣는다. PX4 클라이언트 명령(`build/px4_sitl_default/bin/px4-*`)을 쓰므로 SITL이 어느 터미널에서 돌든 동작. `tools/sitl_fault.sh help`로 전체 목록.
- `gps-off/on`, `link-cut/restore`(브리지 종료/재시작), `dll <0|1|2|3>`(NAV_DLL_ACT), `telemetry-off/on`, `freeze/resume`(PX4 SIGSTOP/CONT), `battery-low/reset`, `takeoff/land/rtl`, `status`, `reset`(전부 원복)
- 폰 쪽 통신 두절은 USB를 뽑으면 됨 (다시 꽂은 뒤 `adb reverse tcp:5760 tcp:5760`)

### Android 앱을 SITL에 붙이기

앱 안에서 mavsdk_server가 돌고, PX4의 Onboard 링크(UDP 14540)를 받는다. QGC(14550)와 동시 연결 가능.

**실기기 (권장)** — 회사 Wi-Fi는 맥↔폰 통신이 막혀 있어(ping 100% 손실) USB로 연결. `adb reverse`는 TCP만 되므로 브리지 사용:
```bash
adb reverse tcp:5760 tcp:5760
python3 tools/mavlink_udp_tcp_bridge.py          # PX4 UDP 14540 <-> TCP 5760
./gradlew installDebug -Pgcs.connectionUrl=tcpout://127.0.0.1:5760
```

**에뮬레이터** — `adb emu redir add udp:14540:14540` 후 기본 빌드(`udpin://0.0.0.0:14540`). 단 Pixel_10(API 37.2, 16KB) 에뮬레이터는 VM 전체가 주기적으로 멈칫해서(앱을 꺼도 system_server가 프레임 스킵) heartbeat timeout으로 연결이 끊겼다 붙었다 함(90초에 4회, 실기기는 0회). 브리지와 동시 사용 불가(같은 호스트 포트 14540).

## 진행 상태

### Week 1 — PX4 생태계 이해 + Drone 직접 비행 (브랜치 `Week1`)

- [x] 1. 환경 구축 — QGC 설치, PX4 v1.17.0 클론, venv, `make px4_sitl` 빌드 성공 (2026-10-27)
- [x] 2. PX4 SITL 실행 — `make px4_sitl sihsim_quadx`, `pxh>`에서 `commander status` → Disarmed / Hold / failsafe no 확인 (2026-10-27)
- [x] 3. QGroundControl 연결 — QGC가 UDP 14550 자동 연결, 툴바 Ready / Hold, 지도에 기체 표시 (취리히 Irchelpark) (2026-10-27)
  - 첫 실행 시 초기 설정 창 + macOS 로컬 네트워크 권한 허용 필요. Spotlight에 안 잡히면 `open -a QGroundControl`
- [x] 4. Drone Telemetry 확인 — QGC 화면 + MAVLink Inspector (2026-10-27)
  - 화면: Ready(Disarmed) / Hold / GPS 10 sats HDOP 0.7 / Battery 100% / Heading 358° / Alt 0.0 m
  - GLOBAL_POSITION_INT lat=473977430, lon=85455930 (degE7 정수 → 47.3977430, 8.5455930), HEARTBEAT 1.0Hz
- [x] 5. ARM — QGC 툴바 Ready → Arm → 슬라이더 (2026-10-28)
  - PX4 로그: `Armed by external command` → 약 10초 후 `Disarmed by auto preflight disarming` (`COM_DISARM_PRFLT`, 이륙 안 하면 자동 Disarm)
  - MAVLink Inspector: `HEARTBEAT.base_mode` = 129 = 128(`SAFETY_ARMED`) + 1(`CUSTOM_MODE_ENABLED`). Disarm 시 1
  - Claude가 SITL을 백그라운드로 띄울 땐 stdin을 FIFO로 연결해야 함 (stdin 없으면 `pxh>` 무한 출력으로 로그 폭증). FIFO에 명령을 써서 pxh 조작 가능
- [x] 6. TAKEOFF — QGC Takeoff 버튼, 10m (2026-10-28)
  - 로그: `Armed by external command` → `Takeoff detected` → 모드 Hold(호버링)
  - `vehicle_local_position.z` ≈ -9.87 (NED 좌표계라 위쪽이 음수)
  - 시뮬 배터리는 ARM 후 `SIM_BAT_DRAIN`(60초)에 따라 줄다가 `SIM_BAT_MIN_PCT`(50%)에서 멈춤. 정상
- [x] 7. LAND — QGC Land 버튼 (2026-10-28)
  - 로그: `Landing detected` → `Disarmed by landing` (착지 감지 시 자동 Disarm), z ≈ 0.01

**알려진 이슈 (macOS + SIH, PX4 v1.17.0) — Week 2에서 원인 확인, v1.18.0-rc1로 해결**: ARM/Disarm 시점에 `wq:hp_default`의 시뮬 센서 모듈(`sensor_baro_sim`, `sensor_mag_sim`, `sensor_gps_sim`, `battery_simulator`) 일부 또는 전부가 실행을 멈춤. 같은 큐의 `system_power_simulator`, `simulator_sih`는 정상
  - 증상: QGC Not Ready, `Preflight Fail: No valid data from Baro 0 / Compass 0`, `Battery unhealthy`, `MAG #0 failed: TIMEOUT!`
  - 확인: pxh에서 `perf`를 두 번 실행해 `*_sim: cycle` 카운트가 늘지 않으면 멈춘 것
  - 복구: `battery_simulator`만 멈췄으면 `battery_simulator stop` → `start`. baro가 멈췄으면 재시작해도 새 인스턴스(#1)가 생기고 Baro 0은 그대로라 **SITL 재시작 필요**
  - ~~근본 원인 미확인~~ → **원인 (2026-11-03)**: POSIX `drv_hrt.cpp`의 `hrt_call_invoke()`가 콜백 중 lock을 풀어 다른 스레드가 HRT 콜아웃 큐(단일 연결 리스트)를 동시에 수정 → 리스트가 찢어져 `ScheduleOnInterval` 모듈들이 짝지어 영구 정지. ARM/Disarm이 아니라 시뮬 시간 특정 시점에 발생(battery+mag ≈17.7s, gps+baro ≈36.6s)
  - 업스트림 수정: PX4 커밋 `9b62a17` "fix(WorkQueue): fix lifetime race between Run() and destruction" (recursive mutex로 콜백 중 lock 유지). v1.17.x엔 없고 v1.18 계열에만 있음 → **v1.18.0-rc1로 업그레이드**, ARM/Disarm 4회 반복에도 4개 센서 정상. v1.17.0 소스는 `~/PX4-Autopilot-v1.17.0`에 백업
  - 재현 기록 (모두 2026-10-28): ①2번째 Disarm에 baro+mag ②ARM에 baro+mag+gps+battery ③LAND Disarm에 battery ④RTL Disarm에 gps. 거의 매번 발생하므로 **비행 전 SITL 재시작을 기본으로**
- [x] 8. RTL — Takeoff → 지도 클릭 Go to location → Return (2026-10-28)
  - 로그: `RTL: start return at 521 m (31 m above destination)` (AMSL, 홈 ≈ 489m) → `RTL: land at destination` → `Landing detected` → `Disarmed by landing`
  - 최종 위치 홈 기준 x=0.26, y=1.36m (약 1.4m 오차)

완료 조건: `QGroundControl → MAVLink → PX4` 관계 설명 가능 + GCS / Flight Controller / Telemetry / Command / MAVLink / MAVSDK / SITL 구분 가능.

### Week 2 — Android GCS Telemetry (브랜치 `Week2`, main에서 분기)

- [x] 1. Android 프로젝트 생성 — 사용자가 Android Studio로 생성(Compose, AGP 9.2.1). `core-ktx 1.19.1`이 API 37 요구 → compileSdk 36.1→37.1 (2026-11-03)
- [x] 2~3. MAVSDK 연결 + Vehicle Discovery — `MavsdkServer.run(url)`은 첫 HEARTBEAT까지 블로킹(=Discovery), 반환된 gRPC 포트로 `io.mavsdk.System` 생성. `core.connectionState`로 Connected/Disconnected. SITL 종료 → heartbeat timeout(3s) → DISCONNECTED → 재시작 시 자동 재연결 확인 (2026-11-03)
  - `mavsdk-server` AAR이 `libc++_shared.so`를 안 담고 있어 크래시 → NDK r27.3 것을 `app/src/main/jniLibs`에 번들 (16KB 정렬 확인)
- [x] 4. Telemetry — Battery → GPS → Altitude → Heading → Flight Mode(+Armed) 순서로 하나씩 연결 (2026-11-03)
  - 구조: `MavsdkDroneDataSource`(MAVSDK는 여기만) → `DefaultDroneRepository`(스트림별 `DroneState` 갱신 함수를 merge+scan) → `StateFlow<DroneState>` → `DashboardViewModel` → Compose
  - Battery `remainingPercent`는 MAVSDK 4.x에서 0~100. Altitude는 `relativeAltitudeM`(홈 기준), GPS는 fix ≥ 3D면 available
- [x] 5. Compose Dashboard + 완료 조건 — QGC로 Takeoff → Go to → RTL → 착륙하는 동안 폰 앱에서 Flight Mode(HOLD→RETURN→HOLD), Armed, Altitude(0→2.7→29.8m→0), Heading(4°→93°→276°→3°), 위경도가 동시에 변함, 연결 끊김 없음 (2026-11-03)
  - 우연히 겪은 Failure: v1.17.0 센서 멈춤 중 앱이 GPS NO FIX / Flight Mode LAND(blind land failsafe)를 그대로 표시 → Week 4 소재
- [x] 6. 수동 DI → Hilt 전환 — `GcsApplication`(`@HiltAndroidApp`), `di/DroneModule.kt`(`@ApplicationScope` CoroutineScope, `@MavsdkConnectionUrl`, `DroneRepository` `@Binds`), DataSource/Repository `@Singleton @Inject`, `@HiltViewModel` + `hiltViewModel()`. 실기기 + SITL에서 연결/텔레메트리, pxh `commander takeoff`로 Armed TRUE·Altitude 2.6m 갱신 확인 (2026-11-05)

### Week 3 — Android에서 Drone Command (브랜치 `Week3`, Week2를 main에 ff 머지 후 분기)

- [x] 1. ARM — `DroneCommand`/`CommandResult`/`CommandState`(core/model), `MavsdkDroneDataSource.arm()`(`action.arm().await()`), `DefaultDroneRepository.runCommand`가 `ActionException(code, description)` → `CommandResult.Failure`로 변환(MAVSDK 타입 차단), `DashboardViewModel.onCommand`가 명령별 Idle→Running→Success/Failed 관리(Running 중 중복 전송 차단) (2026-11-05)
  - 실기기: ARM 탭 → `arm accepted` / PX4 `Armed by external command` / 화면 ACCEPTED + Armed TRUE → 약 10초 후 `Disarmed by auto preflight disarming`으로 Armed FALSE, 명령 상태는 ACCEPTED 그대로
  - 핵심: Command 결과(ACK 수락)와 기체 상태(Telemetry)는 별개. 상태 판단은 항상 Telemetry로
- [x] 2~4. TAKEOFF / LAND / RTL — `action.takeoff()/land()/returnToLaunch().await()`, 계층마다 메서드 하나 + `DroneCommand` enum 항목 추가 (2026-11-05)
  - Disarm 상태에서 TAKEOFF → **ACCEPTED**, Flight Mode TAKEOFF로 바뀌지만 Armed FALSE / 0m (모드만 전환). 이어서 ARM → 즉시 `Takeoff detected` (미리 걸린 모드대로 이륙)
  - RTL(2.5m 호버링 중) → Flight Mode RETURN → `RTL: start return at 492 m (3 m above destination)` → `land at destination` → `Disarmed by landing`
  - 완료 조건: ARM → TAKEOFF(HOLD, 2.4m) → LAND(Flight Mode LAND, 1.6m) → `Disarmed by landing`(HOLD, Armed FALSE, 0.2m). 네 명령 모두 앱 버튼으로, 상태 변화는 앱 Telemetry로 확인

### Week 4 — GCS Failure Handling (브랜치 `Week4`, Week3를 main에 ff 머지 후 분기)

- [x] 공통 설계 (2026-11-05)
  - `DroneState.connection: ConnectionStatus`(SEARCHING / CONNECTED / LOST — 처음 못 찾은 것과 끊긴 것을 구분), `gpsAvailable: Boolean?`(null=모름), `receivedAt: Map<TelemetryField, Long>`(필드별 수신 시각, `SystemClock.elapsedRealtime` monotonic)
  - `DroneWarningPolicy.evaluate(state, nowMs)` 순수 함수 → `DroneWarningState`. 기준: stale 3초(HEARTBEAT timeout과 동일), low battery < 20%. JVM 단위 테스트 7개 (`DroneWarningPolicyTest`)
  - ViewModel이 500ms 시계 Flow를 `combine` — "안 오는 것"은 이벤트가 없어서 시계 없이는 감지 불가
  - UI: 경고 배너, stale 값은 회색 + `Last update Ns ago`, LOST 시 HEARTBEAT 값(Armed/Mode)은 `Last known value`, 미연결 시 명령 버튼 비활성
  - `CommandFailureReason`(NOT_CONNECTED / REJECTED / BUSY / TIMEOUT / UNKNOWN)으로 MAVSDK `ActionResult` 분류, 사유별 운용자 안내 문구
- [x] 1. Connection Loss — `kill -STOP <px4 pid>` → 약 2초 후 CONNECTION LOST 배너, 값 전부 회색 + 경과 시간, 버튼 비활성 → `kill -CONT` → 자동 복구
- [x] 2. Telemetry Stale — pxh `mavlink stream -u 14580 -s GLOBAL_POSITION_INT -r 0` (앱 쪽 Onboard 링크만) → **CONNECTED인데** TELEMETRY LOST, Altitude/Heading/위경도만 `Last update 6s ago`. 복구: `-r 50`
- [x] 3. GPS Lost — `param set SYS_FAILURE_EN 1` → `failure gps off` → GPS SIGNAL LOST / NO FIX. 위경도는 stale 아님(EKF 추정치가 계속 옴) → "No GPS fix — estimated / last known position" 표시. 복구: `failure gps ok`
- [x] 4. Low Battery — `param set SIM_BAT_MIN_PCT 10`, `SIM_BAT_DRAIN 20` → 이륙 → 10%에서 LOW BATTERY 배너 + 빨간 값. PX4도 `Low battery` 경고. 테스트 후 50 / 60 / `SYS_FAILURE_EN 0`으로 원복
- [x] 5. Command Failure
  - REJECTED: GPS failure 상태에서 ARM → PX4 `Arming denied: Resolve system health failures first` → 앱 REJECTED / COMMAND_DENIED, Armed FALSE 유지
  - TIMEOUT: PX4 SIGSTOP 직후 ARM → 앱 NO RESPONSE(TIMEOUT) → SIGCONT 하자 PX4 `Armed by external command`, 앱 Armed TRUE. **Timeout ≠ 미실행** (소켓에 쌓인 명령이 뒤늦게 실행됨)
- [x] 6. 위치 신뢰성 + 시각 표시 개선 (2026-11-05)
  - GPS fix 없음 또는 `health.isGlobalPositionOk == false`면 들어오는 위경도를 **버리고** 마지막 GPS 위치 유지(`DroneState.withPosition`). 고도는 기압계 기반이라 계속 갱신. `TelemetryField`를 POSITION(위경도)/ALTITUDE로 분리. EKF만 불신하면 POSITION UNRELIABLE 배너
  - 수신 시각을 `Timestamp(elapsedMs, epochMs)` 두 시계로 저장 → `Last update 17:36:45 (10s ago)`. 연결 끊기면 Armed/Mode에 `Last known value — link lost 17:38:20 (22s ago)`
  - 실기기: `failure gps off` 후 10초 지나도 위경도 17:36:45 값 고정, 고도/heading은 계속 갱신. 단위 테스트 10개
- [x] 7. 통신 두절 failsafe 재현 — PX4는 그대로 두고 **브리지만 kill** (현장과 같은 상황: 기체는 계속 비행, 링크만 끊김). PX4가 MAVSDK를 GCS로 인식(`Connection to ground station lost` / `GCS connection regained`). 브리지 재시작 시 앱 자동 재연결
  - `NAV_DLL_ACT=0`(**PX4 기본값**, `COM_DL_LOSS_T=10`): 18초 지나도 failsafe 없음, HOLD로 계속 호버링
  - `NAV_DLL_ACT=2`(RTL): `Failsafe activated: entering Hold for 5 seconds` → `RTL: start return` → 착지·Disarm. 끊긴 동안 앱은 HOLD/Armed TRUE(last known)를 보여줬지만 재연결하니 실제는 착륙·Disarm 완료 → 끊긴 동안 기체 상태는 GCS가 알 수 없음
  - 테스트 후 `NAV_DLL_ACT 0`, `SYS_FAILURE_EN 0` 원복
- [x] 8. 거부 사유 + 통신 두절 예상 동작 (2026-11-05)
  - `telemetry.statusText`(STATUSTEXT) 수신 → 최근 5개 `Vehicle messages` 표시. 명령 실패 시 보낸 시각 이후의 WARNING 이상 메시지를 최대 500ms 기다려 `CommandResult.Failure.vehicleMessage`로 첨부 (ACK와 STATUSTEXT는 순서 보장 없음)
  - 연결될 때마다 `param.getParamInt("NAV_DLL_ACT" / "COM_DL_LOSS_T")` → `LinkLossPolicy`. LOST 동안 `LinkLossOutlook`(Unknown / NoAction / Pending / Triggered) 표시
  - 실기기: GPS off + ARM → `PX4: Arming denied: Resolve system health failures first`. `NAV_DLL_ACT=2` + 이륙 + link-cut → "will enter RETURN in ~7s" → "has likely entered RETURN (~6s ago). Unconfirmed until reconnected" → 재연결 시 실제 RETURN / 착지 중 확인
  - 한계: 파라미터는 연결 시점에만 읽음 (연결 중 변경은 재연결해야 반영). 예상 시간은 GCS LOST 판정(3초)과 PX4 판정의 차이만큼 오차
- [x] 9. 앱에서 통신 두절 failsafe 설정 (2026-11-05)
  - `Link loss failsafe` 섹션: DISABLED / HOLD / RETURN / LAND (TERMINATE·DISARM은 공중 사고 위험이라 제외). `param.setParamInt("NAV_DLL_ACT")` → **성공/실패와 무관하게 다시 읽어** 기체 값으로 판정·표시 (쓰기 TIMEOUT이어도 실제 반영됐을 수 있음). 표시는 "쓰려던 값"이 아니라 "기체에서 읽은 값"
  - 설정은 기체(FC)에 저장되고 GCS는 쓰기만 한다 — 끊긴 순간 GCS는 아무것도 못 하므로. QGC는 Vehicle Setup → Safety → Data Link Loss에서 같은 파라미터를 씀
  - QGC가 켜져 있으면 PX4는 GCS가 살아 있다고 보고 앱 링크를 끊어도 failsafe 안 함 → 실험 시 QGC 종료
  - 실기기: 앱 RETURN → PX4 `NAV_DLL_ACT : 2`, 앱 DISABLED → `0` 확인
  - `sitl_fault.sh`: px4 클라이언트가 간헐적으로 멈춤 → 5초 timeout + 3회 재시도
  - 버그 수정: 땅에서 Disarm 상태로 끊겨도 "will enter RETURN" 카운트다운을 보여줬음. PX4 failsafe는 Armed일 때만 동작 → 끊기기 직전 Armed=FALSE면 `LinkLossOutlook.Disarmed`("no failsafe expected"). 실기기 확인
- 명령 "수락"과 "목표 달성"(예: 착지 완료)의 연결은 하지 않기로 함 — PX4가 Flight Mode(HEARTBEAT)와 landed state로 이미 제공하므로 앱이 별도 상태를 만들 필요 없음
- [x] 완료 조건 — Connection Lost / Telemetry Stale / Low Battery / GPS Lost / Command Failed 모두 앱에서 표현, 실기기 확인. Week4를 main에 ff 머지 (2026-11-09)

**Week 4 핵심 질문 — 답 (실험 근거)**
1. Telemetry가 끊겼는데 마지막 값을 계속 보여줘도 되는가? → **보여주되 "현재 값"처럼 보이면 안 된다.** 값을 지우면 운용자가 마지막 상태(고도·위치)를 잃으므로 유지하고, 회색 + 수신 시각 + 경과 시간(`Last update 17:36:45 (10s ago)`)으로 과거 값임을 표시. 판단 기준은 연결 여부가 아니라 **필드별 수신 시각** — 연결(HEARTBEAT)은 살아 있는데 위치 스트림만 끊길 수 있음(Scenario 2: CONNECTED인데 Altitude/위경도만 stale)
2. 마지막 GPS는 현재 위치인가 과거 위치인가? → **과거 위치다.** 게다가 "계속 들어오는 위경도"도 현재 위치라는 보장이 없다: GPS가 꺼져도 EKF 추정치가 계속 와서 stale 판정에 안 걸림(Scenario 3). 그래서 fix 없음/`isGlobalPositionOk == false`면 들어오는 값을 버리고 마지막 GPS 위치를 시각과 함께 고정 표시
3. Connection Lost와 Drone Lost는 같은 의미인가? → **다르다.** Connection Lost는 "GCS가 기체 상태를 모른다"일 뿐 기체는 계속 비행한다. 브리지만 끊었을 때 앱은 HOLD/Armed(last known)를 보여줬지만 실제 기체는 `NAV_DLL_ACT=2`에 따라 RTL → 착륙·Disarm까지 끝냄. 끊긴 동안 GCS가 할 수 있는 건 기체에 미리 설정된 failsafe로 **예상**하는 것뿐(`LinkLossOutlook`, "Unconfirmed until reconnected"), 확인은 재연결 후
4. Command가 Timeout이면 Drone이 명령을 수행하지 않은 것인가? → **모른다(응답만 잃었을 수 있다).** PX4 SIGSTOP 중 ARM → 앱 TIMEOUT → SIGCONT 하자 쌓여 있던 명령이 실행돼 Armed TRUE. 그래서 Timeout을 "실패"로 단정하지 않고 Telemetry로 실제 상태를 확인하며, 파라미터 쓰기도 결과와 무관하게 다시 읽어 기체 값으로 판정

## Phase 2 진행 상태

### Week 1 — Baseline & C++ 기초 ① (브랜치 `phase2-week1`)

- [x] Android 기준선 분석 (2026-11-09) — `docs/architecture.md`(구조·데이터 흐름·명령·연결 끊김·테스트 현황·Phase 2 진단), `docs/environment.md`(버전)
  - 기존 단위 테스트 18개 통과(`./gradlew testDebugUnitTest`). 테스트는 `core.model` 순수 함수만 다룬다. Repository/ViewModel은 DataSource가 구체 클래스 + MAVSDK 타입 반환 + `SystemClock`/`Log` 직접 호출이라 JVM 테스트 불가 → W5/W6에서 필요할 때 interface/Clock 추출 (지금은 안 고침)
  - 앱의 mavsdk_server는 logcat에 `MAVSDK version: 0.0.0`으로 찍힘 (AAR 빌드에 버전 태그 없음). 버전은 Gradle 좌표 4.1.0으로 관리
- [x] C++ 기초 ① (2026-11-13) — 진행 상세·결과는 `tools/cpp-link-monitor/learn/week1/NOTES.md` (단계 1~5 표)
  - 에디터: Cursor + clangd 확장 (learn/에서는 Cursor Tab 끄기 권장). `compile_flags.txt`는 아직 안 만듦(제안만 함)
  - 1단계 컴파일/링크: 완료 (2026-11-10) — 빈 파일→링크 에러 `_main`, 오타→컴파일 에러, 정상→`.ii` 83,248줄·`nm` T/U·`otool -L`. 확인 질문 2개 답변 정답
  - 2단계 header/source 분리: 실습 완료 (2026-11-10) — `nm` T/U, 링크 성공, 실험 A(.o 빠짐)=링크 에러·B(include 빠짐)=컴파일 에러. 확인 질문 정답
  - 3단계 변수/타입/const: 완료 (2026-11-10) — 미초기화 변수 쓰레기 값, double→int 절삭, 둘 다 경고만 → `-Werror`로 에러화. 
  - 4단계 참조/포인터: 완료 (2026-11-12) — `int& r;` 컴파일 에러(requires an initializer) 실험, 2번 답(포인터는 "없음" 표현 = Kotlin `null`)은 사용자가 물어봐서 Claude가 알려 줌
  - 5단계 DroneWarningPolicy → C++ (`05-warning-policy/`): 5-1(`enum class`/`struct`/`std::optional`), 5-2(header/source 분리 + `assert` 테스트, `!optional` 함정을 테스트가 잡는 실험), 5-3(필드별 수신 시각 stale, `std::map`/`std::set`, 테스트 7개 통과, `>`→`>=` 경계값 실험: 3000ms 정확히 그 값의 assert만 잡음) 완료 (2026-11-13)
  - 사용자가 코드 작성을 어려워해 2단계부터 코드를 주고 직접 타이핑하게 함. 실행 결과는 Claude가 파일·바이너리로 직접 확인(저장 안 됨/`ptr` 대신 `*ptr` 같은 실수를 사용자가 "잘 나왔다"고 넘긴 적 있음). 사용자는 확인 질문을 바로 이해하지 못했음 → 질문 전에 개념(비유·표·실험 결과 연결)부터 설명
  - 사용자가 코드를 직접 작성, Claude는 설명·리뷰만. 사용자가 설명 줄까지 터미널에 붙여 넣는 일이 있었음 → 명령은 주석 없는 코드 블록으로만 준다
  - 사용자는 컴파일 에러를 끝부분(note)만 붙여 넣는 경향 → Claude가 직접 빌드해서 맨 위 `error:` 줄 확인. "다했다"고 해도 일부 단계만 했을 수 있어 파일로 확인
- [x] 주말 검증 (2026-11-13) — 상세 `docs/verification/phase2-week1-weekend.md`
  - 실기기 SITL 연결, Takeoff/Land 3/3, Connection Loss(`NAV_DLL_ACT=2`, link-cut → RTL·착지·Disarm → 재연결 시 실제 상태 반영) 3/3, C++ `-Werror` 클린 빌드·테스트 7개 통과
  - 발견: 착지 후 Altitude `-0.0m` 표시 (평일 작업 후보). 이전 세션 파라미터(`SYS_FAILURE_EN 1`, `NAV_DLL_ACT 1`)가 남아 있었음 → 원복, 실험 뒤 `sitl_fault.sh status` 확인

### Week 2 — Mission Planner & C++ 기초 ② (브랜치 `phase2-week2`)

- 계획: Android A1 모델 → A2 유효성 검사 → A3 Fake 기반 ViewModel 테스트 → A4 지도 UI / C++ week2 1~5단계(class·생성자/소멸자 → Stack/Heap·`leaks` → vector/string → optional → unique_ptr·RAII). 이번 주는 Mission 업로드/실행 안 함(Week 3)
- 지도: **MapLibre + OpenFreeMap** 스타일(`https://tiles.openfreemap.org/styles/liberty`, 키 불필요, SLA 없음). OSM attribution 표시 필요. 오프라인 지도는 후보로만 기록
- [x] A1. Domain Model (2026-11-20) — `core/mission/MissionPlan.kt`: `Waypoint(latitudeDeg, longitudeDeg, relativeAltitudeM)`(WGS84 도 단위, 홈 기준 상대고도·위쪽 +), 불변 `MissionPlan`의 `add/remove/move/updateAltitude`는 새 plan 반환, 잘못된 index는 `IndexOutOfBoundsException`(호출 코드 버그). 값 검사는 A2 `MissionValidator`로 분리. `MissionPlanTest` 11개, 전체 29개 통과
- [x] A2. 유효성 검사 (2026-11-20) — `core/mission/MissionValidator.kt`: `validate(Waypoint): List<WaypointProblem>`(추가 전 거부용), `validate(MissionPlan): List<MissionValidationError>`(Empty / InvalidWaypoint(index, problem) / TooCloseToPrevious). 첫 문제에서 멈추지 않고 전부 모음. 규칙: 위도 ±90·경도 ±180·NaN/Inf 거부, 고도 2~120m(경계 포함), 연속 Waypoint 1m 미만(haversine, 수직 이동만도 거부). degE7 정수·NED z(음수) 그대로 넣는 실수를 테스트로 고정. `MissionValidatorTest` 13개, 전체 42개 통과. 경계 실험: `<`→`<=`로 바꾸면 `altitude boundaries are inclusive` 1개만 실패
- [x] A3. Fake 기반 테스트 (2026-11-20) — `domain/mission/MissionPlanRepository`(interface, `plan: StateFlow`, `save`) / `data/mission/InMemoryMissionPlanRepository`(`@Singleton`, Hilt `MissionModule`) / `feature/mission/MissionPlannerViewModel`(`@HiltViewModel`). 편집 규칙: 추가·고도 변경은 그 Waypoint가 잘못되면 **거부하고 plan 유지**(`EditRejection`: NotANumber / InvalidWaypoint / TooCloseToPrevious), 삭제·순서 변경은 거부하지 않고 결과 문제를 `errors`로 표시(고치는 중간 상태를 막지 않음). 새 Waypoint 고도는 마지막 것 상속(없으면 10m, QGC 방식)
  - 테스트: `testing/FakeMissionPlanRepository`(시작 plan 지정 + `savedPlans` 기록 → "거부된 편집은 저장 안 됨" 검증), `testing/MainDispatcherRule`, `kotlinx-coroutines-test` 1.10.2. `MissionPlannerViewModelTest` 10개, 전체 52개 통과 + `assembleDebug` 성공. Phase 1의 "ViewModel JVM 테스트 불가" 문제를 Mission 쪽은 interface 의존으로 해결
  - 함정: `backgroundScope.launch { uiState.collect() }`는 줄만 서고 실행 안 됨 → 9개 실패. `launch(UnconfinedTestDispatcher(testScheduler))`로 즉시 구독
- [x] A4-1. Navigation (2026-11-20) — Grider_Rider `compose/navigation/`(Screen.kt + NavGraph.kt) 패턴: `navigation/Screen.kt`(`sealed class Screen(route)` + `TopLevelDestination` enum), `navigation/GcsNavGraph.kt`(Scaffold 하단 탭 + NavHost, 화면은 navController 대신 콜백, ViewModel은 Route 안 `hiltViewModel()`). 탭 이동은 `popUpTo(start){saveState}` + `launchSingleTop` + `restoreState`. `navigation-compose` 2.8.5 명시(Grider와 동일, 전엔 hilt-navigation-compose가 2.5.1을 간접 포함). material-icons 없음 → 탭 아이콘은 vector drawable. Mission 화면은 뼈대(Waypoint 수/문제 수)
  - 실기기(SM-A325N): Dashboard↔Mission 탭 전환, Mission에서 BACK → Dashboard, Dashboard에서 BACK → 앱 종료 확인
- [x] A4-2. 지도 + Waypoint 편집 (2026-11-20) — MapLibre Android 13.7.1(2026-10-15, `libmaplibre.so` zip·ELF LOAD 모두 16KB 정렬 확인), `GcsApplication`에서 `MapLibre.getInstance`. `feature/mission/MissionMap.kt`: `AndroidView(MapView)` + 화면 Lifecycle을 MapView에 전달(`MapViewLifecycle`), GeoJSON source 3개(경로선/Waypoint 번호/기체) + style layer, 텍스트 폰트는 liberty의 `Noto Sans Bold`. GeoJSON 좌표는 (경도, 위도) 순서. 카메라: 저장 위치(`rememberSaveable CameraPosition`) > 첫 Waypoint > 기체, zoom 17. `MissionPlannerScreen`: 지도(위) + 거부 사유/plan 문제/Waypoint 목록(고도 입력 Done 시 제출, ▲▼✕), OSM attribution 텍스트
  - ViewModel이 `DroneRepository`도 받아 `VehicleMarker(lat, lon, current)` 제공 — 연결 끊김/GPS·EKF 불신이면 `current=false` → 회색 마커(Dashboard와 같은 규칙). `testing/FakeDroneRepository` 추가, ViewModel 테스트 14개, 전체 56개 통과
  - 버그 수정: 지도 첫 로드의 세계 전체 화면이 camera-idle로 "저장 위치"가 돼서 기체 위치로 이동 안 함 → 초기 위치를 잡은 뒤부터만 저장
  - 실기기 + SITL: 지도가 기체(Irchelpark, 노란 마커)로 이동, 탭 3번 → Waypoint 1·2·3 + 경로선, 같은 지점 재탭 → `Rejected: only 0.0 m from the previous waypoint`, 고도 500 → `at most 120 m` 거부·입력칸 실제값 10으로 복귀, `abc` → `not a number`, 30 → 반영, #3 ▲ → 순서 변경, #1 ✕ → 삭제, 탭 전환 후 plan·카메라 유지. (adb `input keyevent ENTER`는 포커스가 MapView로 가면 지도 줌이 됨 — 테스트 조작 부작용, 소프트 키보드 Done과 무관)
- **아키텍처 전환 결정 (2026-11-20)** — 사용자가 코드 리뷰를 직접 하기로 해서 멀티모듈 + Clean Architecture로 전환(계획서 9장 "모듈 구성 유지"와 다름). 상세·미정 항목은 `docs/decisions/0001-multi-module-clean-architecture.md`. 확정: data는 drone/mission 분리, UseCase는 모든 기능에, build-logic은 NIA 참고. C++ 1단계는 전환 후로 미룸. 코드 변경 전 계획 승인 받을 것

### 멀티모듈 전환 (브랜치 `phase2-arch`, `phase2-week2`에서 분기 — 끝나면 phase2-week2에 머지)

> **현재: 14단계 완료, 리뷰 완료, 리뷰 수정 10건 반영 (2026-12-02, 빌드·테스트 88개·Konsist 위반 주입 확인).** 남은 것: 실기기+SITL 회귀(링크 두절 설정 쓰기·다시 읽기, Hilt internal ViewModel, Telemetry Stale·Low Battery) → phase2-week2 머지 → C++ 1단계. 상세 [`docs/review/phase2-arch-review.md`](docs/review/phase2-arch-review.md)

계획 14단계(결정 `docs/decisions/0001-…`): 1 build-logic → 2 패키지명 → 3 core:model → 4 core:common → 5 core:domain(UseCase 전부) → 6 core:testing → 7 data:mission → 8 data:drone → 9 designsystem → 10 core:navigation + Navigation 3 → 11 feature api/impl → 12 app 정리 → 13 Konsist 규칙 테스트 + 문서 → 14 실기기 회귀. **단계마다 커밋 → 사용자 리뷰 승인 → 다음 단계.** C++ 1~5단계도 이번 주 안에 진행(사용자 결정)

- [x] 1. build-logic (2026-11-20) — `build-logic/convention`(NIA 방식, `settings.gradle.kts`의 `includeBuild`). 플러그인 6개: `px4gcs.android.application(.compose)`, `android.library(.compose)`, `jvm.library`, `hilt`(JVM=hilt-core / Android=hilt 플러그인+hilt-android). feature api/impl 플러그인은 참조할 모듈이 생기는 11단계에서 추가. 공통값: compileSdk 37.1, minSdk 24, targetSdk 36, Java/Kotlin 11. AGP 9 내장 Kotlin이라 kotlin-android 플러그인 없음. `.kt`에서 `Property = 값`은 `org.gradle.kotlin.dsl.assign` import 필요
  - 검증: 전환 전후 `:app` 의존성 해석 결과 동일(runtime 165 / unitTest 169개), APK badging(package·compileSdk 37·targetSdk 36) 동일, 단위 테스트 56개 통과, 실기기 Dashboard/Mission 탭 정상
- [x] 2. 패키지명 (2026-11-20) — `com.example.android_px4_gcs` → `io.github.hoonjaegui.px4gcs` (namespace·applicationId·소스 경로, `git mv`로 이력 유지). 기존 앱은 기기에서 삭제. 주의: 패키지 변경 직후 Hilt 생성 코드가 옛 패키지를 참조해 `hiltJavaCompileDebug` 실패 → `./gradlew clean` 필요. 테스트 56개, 실기기 실행 확인
- [x] 3. `:core:model` (2026-11-20) — JVM 모듈(`px4gcs.jvm.library`, Android API 쓰면 컴파일 에러). 패키지 `core.model.drone`(DroneState, FlightMode, Command*, VehicleStatus 타입, DroneWarningState) / `core.model.mission`(Waypoint, MissionPlan, WaypointProblem, MissionValidationError). 엔티티 자체 규칙(`DroneState.withPosition`, `MissionPlan.add/move…`)은 모델에 남김
  - 정책(`DroneWarningPolicy`, `LinkLossOutlookPolicy`(← `LinkLossOutlook.of`), `MissionValidator`)은 5단계에 `:core:domain`으로 옮길 패키지명(`core.domain.*`)으로 app에 임시 배치. UI 상태 `CommandState` → `feature.dashboard`
  - `flightMode: String` → `FlightMode` enum(MAVSDK 15개 값 1:1, data에서 변환, 화면 문구는 Dashboard `label()`). 실기기 표시 확인은 8단계 SITL 때
  - `settings.gradle.kts`에 `TYPESAFE_PROJECT_ACCESSORS`(→ `projects.core.model`). 테스트 56개(app 45 + core:model 11)
- [x] 4. `:core:common` (2026-11-20) — JVM + Hilt. `@ApplicationScope`(SupervisorJob + Default — 기존과 동일), `@Dispatcher(Px4Dispatchers.IO/Default)`(NIA `NiaDispatchers` 방식, `Dispatchers.IO` 직접 사용 제거), `Clock` interface(`elapsedRealtimeMs`/`epochMs`). Android 구현 `AndroidClock`은 app `di/`. **data → di 역방향 의존 해소**(ApplicationScope). `MavsdkConnectionUrl`은 drone 전용이라 8단계에서 data:drone으로. `SystemClock` 직접 호출 제거(Repository, DashboardViewModel — VM의 tick flow는 `ticker`로 이름 변경). 테스트 56개, 실기기 실행·mavsdk_server 시작 확인
- [x] 5. `:core:domain` (2026-11-20) — JVM, `api(core:model, core:common, coroutines)`, `javax.inject`만(Hilt 모름). Repository interface 2개 + 정책 3개(DroneWarningPolicy, LinkLossOutlookPolicy, MissionValidator) + **UseCase 10개**: drone(`ObserveDroneStatus`(상태+경고+500ms ticker — VM에 있던 "안 오는 것 감지"를 domain으로), `ExecuteDroneCommand`(명령 4개 하나로), `SetLinkLossAction`, `ObserveVehiclePosition`), mission(`ObserveMissionPlan`(plan+검증), `AddWaypoint`, `UpdateWaypointAltitude`, `RemoveWaypoint`, `MoveWaypoint`, `ClearMissionPlan`). 결과 타입은 model(`DroneStatus`, `VehiclePosition`, `ValidatedMissionPlan`, `MissionEditResult/Rejection`)
  - ViewModel 2개는 UseCase만 주입(Repository·Clock 직접 의존 제거). Mission VM은 입력 문자열 해석(NotANumber)과 거부 표시만, 편집 규칙은 UseCase
  - 새 규칙: `SetLinkLossActionUseCase`가 TERMINATE/DISARM/UNKNOWN을 `IllegalArgumentException`으로 거부(전에는 화면이 선택지를 안 보여주는 것으로만 막음)
  - 테스트 69개(app 9 / model 11 / domain 49). domain 테스트용 Fake·`TestClock`(runTest 가상 시간에 묶음)은 6단계에서 `:core:testing`으로 옮길 패키지명으로 domain test에 임시 배치. 변이 실험: ticker를 한 번만 emit하게 바꾸면 stale 테스트 실패. 실기기: Waypoint 추가·중복 탭 거부 확인
- [x] 6. `:core:testing` (2026-11-20) — JVM. `FakeDroneRepository`(호출 기록 `calls`, 응답 `commandResult`), `FakeMissionPlanRepository`(`savedPlans`), `TestClock`, `MainDispatcherRule`. `api(core:domain, coroutines-test, junit)` → 각 모듈은 `testImplementation(projects.core.testing)` 한 줄. app test의 중복 Fake 삭제. 테스트 69개 그대로
- [x] 7. `:core:data:mission` (2026-11-20) — JVM + Hilt(메모리 저장이라 Android 불필요). `InMemoryMissionPlanRepository` + `di/MissionDataModule`(`internal`, `@Binds` → domain interface). app의 `MissionModule` 삭제 — 앱은 모듈을 의존성에 넣기만 한다. 테스트 70개(+InMemory 1), 실기기 Waypoint 추가·중복 거부
- [x] 8. `:core:data:drone` (2026-11-20) — Android library + Hilt. **MAVSDK를 아는 유일한 모듈**(mavsdk, mavsdk-server, coroutines-rx2, `jniLibs/libc++_shared.so` 모두 여기로, app에서 제거). `MavsdkDroneDataSource`·`DefaultDroneRepository`는 `internal`, `di/DroneDataModule`(@Binds), `di/MavsdkConnectionUrl`(값은 app `AppModule`이 BuildConfig로 제공). MAVSDK→도메인 변환 64줄을 `MavsdkMappers.kt`로 분리(Repository 254→204줄) + `MavsdkMappersTest` 5개(FlightMode 15개 1:1 등). app `di/DroneModule.kt` → `di/AppModule.kt`(URL·Clock만)
  - 검증: 테스트 75개, APK에 `libc++_shared.so`·`libmavsdk_server.so` 포함·16KB 정렬 OK. 실기기+SITL: CONNECTED / Flight Mode `HOLD`(3단계 enum) / 배터리·GPS·고도·heading·위경도 표시, 앱 ARM → PX4 `Armed by external command` → 앱 Armed TRUE·ACCEPTED
- [x] 9. `:core:designsystem` (2026-11-20) — Android library + Compose, `api(material3, ui, ui-graphics)`. `theme/`(Color·Theme·Type, `Androidpx4gcsTheme` → `Px4GcsTheme`), `StatusColors`(Danger/Warning/Stale — Dashboard private 상수였던 것, 지도는 `StatusColors.hex()`로 같은 회색), `component/Notice`, `component/WarningBanner`. 테스트 75개, 실기기 화면 동일
- [x] 10. `:core:navigation` + Navigation 3 (2026-11-20) — NIA `NavigationState`/`Navigator` 이식(Apache 2.0 출처 주석). navigation3 **1.2.0**(1.2.2는 2026-11-19 배포라 너무 새로움, NIA와 같은 버전), `lifecycle-viewmodel-navigation3` 2.11.0(lifecycle과 동일), kotlinx-serialization 플러그인(NavKey `@Serializable`). Navigation Compose 2.8.5 제거. app `GcsNavGraph` = Scaffold 하단 탭 + `NavDisplay`, NavKey(`DashboardNavKey`, `MissionPlannerNavKey`)는 11단계에서 feature api로 이동 예정
  - `hiltViewModel()`(hilt-navigation-compose 1.2.0 정식)이 Nav3 화면별 ViewModelStore에서 정상 동작 → NIA의 alpha(`hilt-lifecycle-viewmodel-compose` 1.3.0-alpha02) 불필요
  - `NavigatorTest` 5개(탭 전환·뒤로·기록 안 쌓임·상세 스택·시작 화면 뒤로 금지). 테스트 80개. 실기기: 탭 전환, plan 유지, Mission BACK → Dashboard, Dashboard BACK → 종료
  - 동작 차이: Dashboard 탭으로 가면 Mission 화면이 기록에서 빠져(NIA 규칙) 돌아올 때 ViewModel 새로 생성 → plan은 유지(Repository), 거부 메시지·지도 카메라 위치는 초기화(이전 Navigation Compose는 saveState로 유지)
- [x] 11. feature api/impl (2026-11-20) — convention plugin 2개 추가: `px4gcs.android.feature.api`(library + serialization + `api(core:navigation)`), `px4gcs.android.feature.impl`(library + compose + hilt + designsystem·navigation·lifecycle compose·hiltViewModel + test에 core:testing). 모듈 4개: `:feature:{dashboard,mission}:api`(NavKey만), `:impl`(Screen·ViewModel·`navigation/*EntryProvider`의 `dashboardEntry()`/`missionPlannerEntry()`). impl은 domain·자기 api를 각자 build 파일에 명시. 패키지 `feature.*.impl`
  - MapLibre 의존성·초기화를 mission:impl로(`MissionMap`의 `MapLibre.getInstance`, `GcsApplication`은 빈 클래스). app 의존성 정리(core:domain/model/maplibre/lifecycle 등 직접 의존 제거). 테스트 80개(Mission VM 테스트 8개는 feature:mission:impl로), 실기기 정상
- [x] 12. `:app` 정리 (2026-11-20) — app은 Kotlin 5개(147줄): `GcsApplication`(빈 @HiltAndroidApp), `MainActivity`, `di/AppModule`(URL·Clock), `navigation/GcsNavGraph`·`TopLevelDestination`. 템플릿 `ExampleUnitTest`(2+2) 삭제. `INTERNET` 권한을 쓰는 모듈로 이동(`core:data:drone`, `feature:mission:impl` manifest) — 병합 APK에 그대로 포함 확인. 참고: 병합 APK의 `ACCESS_FINE/COARSE_LOCATION`·`ACCESS_NETWORK_STATE`는 MapLibre AAR manifest에서 옴(A4-2부터, 이번 변경 아님). 테스트 79개, 실기기 정상
- [x] 13. Konsist + 문서 (2026-11-20) — `:konsist`(JVM 17 — Konsist 0.18.1 요구, 앱에 안 들어가는 테스트 전용 모듈이라 여기만 17) `ArchitectureRulesTest` 규칙 7개: ViewModel은 UseCase만 주입 / UseCase는 domain에 `operator invoke` 1개 / Repository interface는 domain / feature는 core.data import 금지 / 다른 feature impl import 금지 / `io.mavsdk`는 data:drone만 / domain·model은 android import 금지
  - **함정**: 처음엔 위반 파일을 넣어도 7개 다 통과 — `:konsist:test`가 다른 모듈 소스를 입력으로 몰라서 UP-TO-DATE로 건너뜀. 프로젝트 전체 `.kt`를 `tasks.test.inputs`로 선언해 해결. 이후 위반 파일 주입 시 7개 모두 실패(각 1건), 제거 시 통과 확인
  - 문서: 기존 `docs/architecture.md` → `architecture-baseline-phase1.md`(전환 전 기록으로 보존), 새 `docs/architecture.md`(모듈 그래프·규칙과 지키는 수단·흐름·테스트 현황), `environment.md`에 추가 버전·패키지명. 테스트 86개(79 + Konsist 7)
- [x] 14. 실기기 + SITL 회귀 (2026-11-20) — 상세 `docs/verification/phase2-arch-regression.md`. 연결, ARM→TAKEOFF→LAND, 통신 두절(앱에서 RETURN 설정 → link-cut → PX4 RTL·착지 → 재연결 시 실제 상태), 명령 거부(GPS failure + ARM → REJECTED + PX4 사유), Mission(기체 마커 GPS off 회색/on 노랑, Waypoint 3개·순서·삭제·고도 거부) 모두 이전과 동일
  - **발견: PX4 v1.18.0-rc1은 `SYS_FAILURE_EN`이 재부팅 후 적용** — 실행 중 켜고 `failure gps off` 하면 `Timeout waiting for ack`. SITL 재시작 후 동작. `sitl_fault.sh gps-off`도 이 때문에 실패(v1.17.0에선 됐음). GPS 실험은 `param set SYS_FAILURE_EN 1` → SITL 재시작 → `failure gps off` 순서로
  - 실험 후 파라미터 기본값 확인. **전환 14단계 완료 — 사용자 리뷰 후 `phase2-week2`에 머지 예정**
