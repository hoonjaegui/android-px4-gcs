package io.github.hoonjaegui.px4gcs.core.domain.drone

import io.github.hoonjaegui.px4gcs.core.model.drone.CommandResult
import io.github.hoonjaegui.px4gcs.core.model.drone.ConfigurableLinkLossAction
import javax.inject.Inject

/**
 * 통신 두절 시 기체 행동(NAV_DLL_ACT)을 기체에 쓴다. 결과는 기체에서 다시 읽은 값 기준.
 *
 * 인자가 [ConfigurableLinkLossAction]이라 TERMINATE·DISARM은 넘길 수 없다(컴파일 에러).
 * 예전엔 `require`로 런타임에 막았는데, 그러면 잘못 호출했을 때 앱이 크래시한다.
 */
class SetLinkLossActionUseCase @Inject constructor(
    private val repository: DroneRepository,
) {
    suspend operator fun invoke(action: ConfigurableLinkLossAction): CommandResult =
        repository.setLinkLossAction(action.action)
}
