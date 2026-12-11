package com.geely.drivemem.feature.update

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.geely.drivemem.core.model.OtaActionResult
import com.geely.drivemem.core.model.OtaFailure

/** User-facing text for a failed ModeHelper action (same wording as the smali OtaUpdater). */
@Composable
fun OtaActionResult.Failed.text(): String = when (reason) {
    OtaFailure.NotParked -> stringResource(R.string.ota_blocked_not_parked)
    OtaFailure.Charging -> stringResource(R.string.ota_blocked_charging)
    OtaFailure.VehicleStateUnknown -> stringResource(R.string.ota_blocked_unknown)
    OtaFailure.InvalidUrl -> stringResource(R.string.ota_invalid_url)
    OtaFailure.NoHelperUpdate -> stringResource(R.string.ota_no_helper_update)
    OtaFailure.HelperMissing -> stringResource(R.string.ota_helper_missing)
    OtaFailure.HelperMissingForUninstall -> stringResource(R.string.ota_helper_missing_uninstall)
    OtaFailure.HelperOutdatedForUninstall -> stringResource(R.string.ota_helper_outdated_uninstall)
    OtaFailure.BroadcastFailed -> stringResource(R.string.ota_broadcast_failed, detail.orEmpty())
}
