package io.github.hoonjaegui.px4gcs.core.model.drone

/** PX4가 보낸 사람이 읽는 메시지 (MAVLink STATUSTEXT). 예: "Arming denied: Resolve system health failures first". */
data class VehicleMessage(
    val severity: MessageSeverity,
    val text: String,
    val at: Timestamp,
)

enum class MessageSeverity { INFO, WARNING, ERROR }

/**
 * GCS 연결이 끊겼을 때 PX4가 스스로 할 행동 (파라미터 NAV_DLL_ACT, COM_DL_LOSS_T).
 * PX4 기본값은 DISABLED — 끊겨도 현재 모드를 그대로 유지한다.
 */
data class LinkLossPolicy(
    val action: LinkLossAction,
    val timeoutSec: Int,
)

enum class LinkLossAction(
    /** PX4 NAV_DLL_ACT 값. UNKNOWN은 쓸 수 없다. */
    val navDllAct: Int?,
) {
    DISABLED(0), HOLD(1), RETURN(2), LAND(3), TERMINATE(5), DISARM(6), UNKNOWN(null);

    companion object {
        /** PX4 commander_params.yaml의 NAV_DLL_ACT 값. */
        fun fromNavDllAct(value: Int): LinkLossAction = entries.firstOrNull { it.navDllAct == value } ?: UNKNOWN
    }
}

/**
 * GCS에서 기체에 설정할 수 있는 통신 두절 행동.
 * TERMINATE(모터 즉시 정지 → 추락)와 DISARM(공중에서 무장해제)은 사고로 직결되므로 **일부러 없다** —
 * 그 값을 넘기는 코드는 컴파일되지 않는다. (기체에서 읽은 값은 [LinkLossAction]으로 무엇이든 표현한다.)
 */
enum class ConfigurableLinkLossAction(val action: LinkLossAction) {
    DISABLED(LinkLossAction.DISABLED),
    HOLD(LinkLossAction.HOLD),
    RETURN(LinkLossAction.RETURN),
    LAND(LinkLossAction.LAND),
}

/** 연결이 끊긴 지금, 기체가 무엇을 하고 있을 것으로 예상되는가. */
sealed interface LinkLossOutlook {
    /** 기체 설정을 못 읽음. */
    data object Unknown : LinkLossOutlook

    /** NAV_DLL_ACT=0. 기체는 끊기기 전 모드를 계속 수행한다. */
    data object NoAction : LinkLossOutlook

    /** 끊길 때 Disarm 상태였다. PX4 failsafe는 Armed일 때만 동작하므로 아무 일도 없을 것이다. */
    data object Disarmed : LinkLossOutlook

    /** 아직 timeout 전. [remainingSec] 후 [action] 예정. */
    data class Pending(val action: LinkLossAction, val remainingSec: Long) : LinkLossOutlook

    /** timeout이 지남. 기체는 [action]에 들어갔을 것이다 (확인은 재연결 후에만 가능). */
    data class Triggered(val action: LinkLossAction, val sinceSec: Long) : LinkLossOutlook
}
