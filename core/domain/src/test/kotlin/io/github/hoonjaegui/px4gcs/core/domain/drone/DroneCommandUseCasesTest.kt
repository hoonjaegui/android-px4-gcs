package io.github.hoonjaegui.px4gcs.core.domain.drone

import io.github.hoonjaegui.px4gcs.core.model.drone.CommandFailureReason
import io.github.hoonjaegui.px4gcs.core.model.drone.CommandResult
import io.github.hoonjaegui.px4gcs.core.model.drone.ConfigurableLinkLossAction
import io.github.hoonjaegui.px4gcs.core.model.drone.DroneCommand
import io.github.hoonjaegui.px4gcs.core.model.drone.LinkLossAction
import io.github.hoonjaegui.px4gcs.core.testing.FakeDroneRepository
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

class DroneCommandUseCasesTest {

    private val drone = FakeDroneRepository()

    @Test
    fun `each command calls the matching repository action`() = runTest {
        val execute = ExecuteDroneCommandUseCase(drone)
        DroneCommand.entries.forEach { execute(it) }
        assertEquals(listOf("arm", "takeoff", "land", "returnToLaunch"), drone.calls)
    }

    @Test
    fun `command failure is passed through unchanged`() = runTest {
        val failure = CommandResult.Failure(CommandFailureReason.REJECTED, "COMMAND_DENIED", "Arming denied")
        drone.commandResult = failure
        assertEquals(failure, ExecuteDroneCommandUseCase(drone)(DroneCommand.ARM))
    }

    @Test
    fun `configurable link loss actions are written as the matching vehicle action`() = runTest {
        val set = SetLinkLossActionUseCase(drone)
        ConfigurableLinkLossAction.entries.forEach { set(it) }
        assertEquals(listOf("DISABLED", "HOLD", "RETURN", "LAND").map { "setLinkLossAction($it)" }, drone.calls)
    }

    @Test
    fun `dangerous link loss actions cannot be chosen from the GCS`() {
        // TERMINATE(추락)·DISARM은 타입에 없어서 UseCase에 넘길 수 없다. 누가 항목을 추가하면 여기서 잡는다.
        val configurable = ConfigurableLinkLossAction.entries.map { it.action }.toSet()
        assertEquals(setOf(LinkLossAction.DISABLED, LinkLossAction.HOLD, LinkLossAction.RETURN, LinkLossAction.LAND), configurable)
    }
}
