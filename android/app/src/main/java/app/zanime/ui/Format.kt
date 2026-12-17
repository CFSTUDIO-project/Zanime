package app.zanime.ui

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import androidx.core.net.toUri
import app.zanime.R
import app.zanime.core.AppError
import java.text.DateFormat
import java.util.Date

@Composable
fun formatLabel(format: String?): String? = when (format) {
    null -> null
    "TV" -> stringResource(R.string.format_tv)
    "TV_SHORT" -> stringResource(R.string.format_tv_short)
    "MOVIE" -> stringResource(R.string.format_movie)
    "OVA" -> stringResource(R.string.format_ova)
    "ONA" -> stringResource(R.string.format_ona)
    "SPECIAL" -> stringResource(R.string.format_special)
    "MUSIC" -> stringResource(R.string.format_music)
    "MANGA" -> stringResource(R.string.format_manga)
    "NOVEL" -> stringResource(R.string.format_novel)
    "ONE_SHOT" -> stringResource(R.string.format_one_shot)
    else -> format
}

@Composable
fun statusLabel(status: String?): String? = when (status) {
    "RELEASING" -> stringResource(R.string.status_releasing)
    "FINISHED" -> stringResource(R.string.status_finished)
    "NOT_YET_RELEASED" -> stringResource(R.string.status_upcoming)
    "HIATUS" -> stringResource(R.string.status_hiatus)
    "CANCELLED" -> stringResource(R.string.status_cancelled)
    else -> null
}

@Composable
fun countryLabel(country: String?): String? = when (country) {
    "JP" -> stringResource(R.string.country_jp)
    "KR" -> stringResource(R.string.country_kr)
    "CN" -> stringResource(R.string.country_cn)
    "TW" -> stringResource(R.string.country_tw)
    else -> null
}

fun errorMessageRes(error: AppError): Int = when (error) {
    AppError.Offline -> R.string.error_offline
    AppError.Timeout -> R.string.error_timeout
    is AppError.Unavailable -> R.string.error_unavailable
    AppError.Unauthorized -> R.string.error_401
    AppError.Forbidden -> R.string.error_403
    AppError.NotFound -> R.string.error_404
    AppError.RateLimited -> R.string.error_429
    is AppError.Unexpected -> R.string.error_unexpected
}

@Composable
fun errorMessage(error: AppError): String = stringResource(errorMessageRes(error))

/** 75 seconds becomes "1:15". */
fun clock(seconds: Int): String = "%d:%02d".format(java.util.Locale.ROOT, seconds / 60, seconds % 60)

fun dateTime(epochMillis: Long): String =
    DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(epochMillis))

/** Opens a web link in the browser or the app that handles it. */
fun Context.openLink(url: String) {
    if (!url.startsWith("https://")) return
    try {
        startActivity(Intent(Intent.ACTION_VIEW, url.toUri()).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    } catch (e: ActivityNotFoundException) {
        Toast.makeText(this, R.string.open_link_failed, Toast.LENGTH_SHORT).show()
    }
}

fun Context.toast(message: String) = Toast.makeText(this, message, Toast.LENGTH_SHORT).show()

fun spotifySearch(query: String): String = "https://open.spotify.com/search/" + android.net.Uri.encode(query)
