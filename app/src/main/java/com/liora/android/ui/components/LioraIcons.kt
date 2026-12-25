package com.liora.android.ui.components

import androidx.annotation.DrawableRes
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.liora.android.ui.icons.LioraUiIcons
import com.liora.android.ui.icons.LioraTransportIcons
import com.liora.android.ui.icons.LioraSettingsTabIcons
import com.liora.android.ui.icons.LioraNavIcons
import com.liora.android.ui.icons.LioraMenuIcons
import androidx.compose.ui.graphics.vector.ImageVector
import com.liora.android.R
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack as AutoMirroredFilledArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight as AutoMirroredFilledKeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.PlaylistAdd as AutoMirroredFilledPlaylistAdd
import androidx.compose.material.icons.automirrored.rounded.ArrowBack as AutoMirroredRoundedArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForwardIos as AutoMirroredRoundedArrowForwardIos
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft as AutoMirroredRoundedKeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.List as AutoMirroredRoundedList
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd as AutoMirroredRoundedPlaylistAdd
import androidx.compose.material.icons.automirrored.rounded.QueueMusic as AutoMirroredRoundedQueueMusic
import androidx.compose.material.icons.automirrored.rounded.Sort as AutoMirroredRoundedSort
import androidx.compose.material.icons.filled.AccountCircle as FilledAccountCircle
import androidx.compose.material.icons.filled.Add as FilledAdd
import androidx.compose.material.icons.filled.ArrowBack as FilledArrowBack
import androidx.compose.material.icons.filled.ArrowDownward as FilledArrowDownward
import androidx.compose.material.icons.filled.ArrowDropDown as FilledArrowDropDown
import androidx.compose.material.icons.filled.ArrowUpward as FilledArrowUpward
import androidx.compose.material.icons.filled.Check as FilledCheck
import androidx.compose.material.icons.filled.ChevronRight as FilledChevronRight
import androidx.compose.material.icons.filled.Clear as FilledClear
import androidx.compose.material.icons.filled.Close as FilledClose
import androidx.compose.material.icons.filled.DeleteOutline as FilledDeleteOutline
import androidx.compose.material.icons.filled.Download as FilledDownload
import androidx.compose.material.icons.filled.Edit as FilledEdit
import androidx.compose.material.icons.filled.Favorite as FilledFavorite
import androidx.compose.material.icons.filled.FavoriteBorder as FilledFavoriteBorder
import androidx.compose.material.icons.filled.GraphicEq as FilledGraphicEq
import androidx.compose.material.icons.filled.Home as FilledHome
import androidx.compose.material.icons.filled.LibraryMusic as FilledLibraryMusic
import androidx.compose.material.icons.filled.MoreVert as FilledMoreVert
import androidx.compose.material.icons.filled.MusicNote as FilledMusicNote
import androidx.compose.material.icons.filled.Person as FilledPerson
import androidx.compose.material.icons.filled.PlayArrow as FilledPlayArrow
import androidx.compose.material.icons.filled.Refresh as FilledRefresh
import androidx.compose.material.icons.filled.Search as FilledSearch
import androidx.compose.material.icons.filled.Settings as FilledSettings
import androidx.compose.material.icons.filled.Shuffle as FilledShuffle
import androidx.compose.material.icons.filled.Sort as FilledSort
import androidx.compose.material.icons.outlined.CameraAlt as OutlinedCameraAlt
import androidx.compose.material.icons.outlined.Delete as OutlinedDelete
import androidx.compose.material.icons.outlined.Home as OutlinedHome
import androidx.compose.material.icons.outlined.LibraryMusic as OutlinedLibraryMusic
import androidx.compose.material.icons.outlined.Person as OutlinedPerson
import androidx.compose.material.icons.outlined.Settings as OutlinedSettings
import androidx.compose.material.icons.rounded.AccountCircle as RoundedAccountCircle
import androidx.compose.material.icons.rounded.Add as RoundedAdd
import androidx.compose.material.icons.rounded.AddPhotoAlternate as RoundedAddPhotoAlternate
import androidx.compose.material.icons.rounded.Album as RoundedAlbum
import androidx.compose.material.icons.rounded.ArrowBack as RoundedArrowBack
import androidx.compose.material.icons.rounded.ArrowDownward as RoundedArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward as RoundedArrowUpward
import androidx.compose.material.icons.rounded.AutoAwesome as RoundedAutoAwesome
import androidx.compose.material.icons.rounded.Bedtime as RoundedBedtime
import androidx.compose.material.icons.rounded.Check as RoundedCheck
import androidx.compose.material.icons.rounded.CheckCircle as RoundedCheckCircle
import androidx.compose.material.icons.rounded.ChevronLeft as RoundedChevronLeft
import androidx.compose.material.icons.rounded.Close as RoundedClose
import androidx.compose.material.icons.rounded.Delete as RoundedDelete
import androidx.compose.material.icons.rounded.DeleteOutline as RoundedDeleteOutline
import androidx.compose.material.icons.rounded.Download as RoundedDownload
import androidx.compose.material.icons.rounded.DragHandle as RoundedDragHandle
import androidx.compose.material.icons.rounded.Edit as RoundedEdit
import androidx.compose.material.icons.rounded.EditNote as RoundedEditNote
import androidx.compose.material.icons.rounded.ErrorOutline as RoundedErrorOutline
import androidx.compose.material.icons.rounded.ExpandMore as RoundedExpandMore
import androidx.compose.material.icons.rounded.Extension as RoundedExtension
import androidx.compose.material.icons.rounded.Favorite as RoundedFavorite
import androidx.compose.material.icons.rounded.FavoriteBorder as RoundedFavoriteBorder
import androidx.compose.material.icons.rounded.Folder as RoundedFolder
import androidx.compose.material.icons.rounded.Fullscreen as RoundedFullscreen
import androidx.compose.material.icons.rounded.FullscreenExit as RoundedFullscreenExit
import androidx.compose.material.icons.rounded.Gradient as RoundedGradient
import androidx.compose.material.icons.rounded.GridView as RoundedGridView
import androidx.compose.material.icons.rounded.Image as RoundedImage
import androidx.compose.material.icons.rounded.Info as RoundedInfo
import androidx.compose.material.icons.rounded.IosShare as RoundedIosShare
import androidx.compose.material.icons.rounded.Language as RoundedLanguage
import androidx.compose.material.icons.rounded.Logout as RoundedLogout
import androidx.compose.material.icons.rounded.Lyrics as RoundedLyrics
import androidx.compose.material.icons.rounded.MoreHoriz as RoundedMoreHoriz
import androidx.compose.material.icons.rounded.MusicNote as RoundedMusicNote
import androidx.compose.material.icons.rounded.NorthEast as RoundedNorthEast
import androidx.compose.material.icons.rounded.NorthWest as RoundedNorthWest
import androidx.compose.material.icons.rounded.OndemandVideo as RoundedOndemandVideo
import androidx.compose.material.icons.rounded.OpenInNew as RoundedOpenInNew
import androidx.compose.material.icons.rounded.Person as RoundedPerson
import androidx.compose.material.icons.rounded.PlayArrow as RoundedPlayArrow
import androidx.compose.material.icons.rounded.PlaylistPlay as RoundedPlaylistPlay
import androidx.compose.material.icons.rounded.QueueMusic as RoundedQueueMusic
import androidx.compose.material.icons.rounded.QueuePlayNext as RoundedQueuePlayNext
import androidx.compose.material.icons.rounded.Radio as RoundedRadio
import androidx.compose.material.icons.rounded.Refresh as RoundedRefresh
import androidx.compose.material.icons.rounded.Reorder as RoundedReorder
import androidx.compose.material.icons.rounded.Schedule as RoundedSchedule
import androidx.compose.material.icons.rounded.SelectAll as RoundedSelectAll
import androidx.compose.material.icons.rounded.SortByAlpha as RoundedSortByAlpha
import androidx.compose.material.icons.rounded.Subtitles as RoundedSubtitles
import androidx.compose.material.icons.rounded.SwapHoriz as RoundedSwapHoriz
import androidx.compose.material.icons.rounded.SwitchAccount as RoundedSwitchAccount
import androidx.compose.material.icons.rounded.ThumbUp as RoundedThumbUp
import androidx.compose.material.icons.rounded.Translate as RoundedTranslate
import androidx.compose.material.icons.rounded.Tune as RoundedTune
import androidx.compose.material.icons.rounded.ViewCarousel as RoundedViewCarousel
import androidx.compose.material.icons.rounded.VolumeDown as RoundedVolumeDown
import androidx.compose.material.icons.rounded.VolumeUp as RoundedVolumeUp


/**
 * Catálogo central de iconos de Liora.
 *
 * Todos los iconos de Material usados por la app se exponen desde aquí para
 * poder cambiarlos o sustituirlos desde un único archivo. Los iconos propios
 * dibujados con Canvas siguen siendo las funciones Liora*Icon de este archivo.
 */
object LioraIcons {
    object AutoMirrored {
    object Filled {
        val ArrowBack: ImageVector get() = LioraMenuIcons.ArrowBack
        val KeyboardArrowRight: ImageVector get() = LioraNavIcons.ChevronRight
        val PlaylistAdd: ImageVector get() = LioraMenuIcons.PlaylistAdd
    }
    object Rounded {
        val ArrowBack: ImageVector get() = LioraMenuIcons.ArrowBack
        val ArrowForwardIos = Icons.AutoMirrored.Rounded.AutoMirroredRoundedArrowForwardIos
        val KeyboardArrowLeft = Icons.AutoMirrored.Rounded.AutoMirroredRoundedKeyboardArrowLeft
        val List = Icons.AutoMirrored.Rounded.AutoMirroredRoundedList
        val PlaylistAdd: ImageVector get() = LioraMenuIcons.PlaylistAdd
        val QueueMusic: ImageVector get() = LioraMenuIcons.AddToQueue
        val Sort: ImageVector get() = LioraMenuIcons.Sort
    }
    }
    object Filled {
        val AccountCircle: ImageVector get() = LioraSettingsTabIcons.AccountCircle.outline
        val Add: ImageVector get() = LioraUiIcons.Plus
        val ArrowBack: ImageVector get() = LioraMenuIcons.ArrowBack
        val ArrowDownward: ImageVector get() = LioraMenuIcons.ArrowDownward
        val ArrowDropDown = Icons.Filled.FilledArrowDropDown
        val ArrowUpward: ImageVector get() = LioraMenuIcons.ArrowUpward
        val Check: ImageVector get() = LioraUiIcons.Check
        val ChevronRight: ImageVector get() = LioraNavIcons.ChevronRight
        val Clear: ImageVector get() = LioraNavIcons.Close
        val Close: ImageVector get() = LioraNavIcons.Close
        val DeleteOutline: ImageVector get() = LioraUiIcons.TrashOutline
        val Download: ImageVector get() = LioraMenuIcons.Download
        val Edit: ImageVector get() = LioraMenuIcons.Edit
        val Favorite: ImageVector get() = LioraUiIcons.HeartFilled
        val FavoriteBorder: ImageVector get() = LioraUiIcons.HeartOutline
        val GraphicEq: ImageVector get() = LioraMenuIcons.GraphicEq
        val Home: ImageVector get() = LioraNavIcons.HomeFilled
        val LibraryMusic: ImageVector get() = LioraNavIcons.LibraryFilled
        val MoreVert: ImageVector get() = LioraNavIcons.MoreVertFilled
        val MusicNote: ImageVector get() = LioraMenuIcons.MusicNote
        val Person: ImageVector get() = LioraMenuIcons.Person
        val PlayArrow: ImageVector get() = LioraTransportIcons.Play
        val Refresh: ImageVector get() = LioraSettingsTabIcons.RefreshMetadata
        val Search: ImageVector get() = LioraNavIcons.SearchOutline
        val Settings: ImageVector get() = LioraNavIcons.SettingsOutline
        val Shuffle: ImageVector get() = LioraTransportIcons.Shuffle
        val Sort: ImageVector get() = LioraMenuIcons.Sort
    }
    val Default: Filled get() = Filled
    object Outlined {
        val CameraAlt = Icons.Outlined.OutlinedCameraAlt
        val Delete = Icons.Outlined.OutlinedDelete
        val Home = Icons.Outlined.OutlinedHome
        val LibraryMusic = Icons.Outlined.OutlinedLibraryMusic
        val Person = Icons.Outlined.OutlinedPerson
        val Settings = Icons.Outlined.OutlinedSettings
    }
    object Rounded {
        val AccountCircle: ImageVector get() = LioraSettingsTabIcons.AccountCircle.outline
        val Add: ImageVector get() = LioraUiIcons.Plus
        val AddPhotoAlternate = Icons.Rounded.RoundedAddPhotoAlternate
        val Album: ImageVector get() = LioraMenuIcons.Album
        val ArrowBack: ImageVector get() = LioraMenuIcons.ArrowBack
        val ArrowDownward: ImageVector get() = LioraMenuIcons.ArrowDownward
        val ArrowUpward: ImageVector get() = LioraMenuIcons.ArrowUpward
        val AutoAwesome: ImageVector get() = LioraSettingsTabIcons.DynamicStyle.outline
        val Bedtime: ImageVector get() = LioraMenuIcons.Bedtime
        val Check: ImageVector get() = LioraUiIcons.Check
        val CheckCircle = Icons.Rounded.RoundedCheckCircle
        val ChevronLeft: ImageVector get() = LioraNavIcons.ChevronLeft
        val Close: ImageVector get() = LioraNavIcons.Close
        val Delete: ImageVector get() = LioraUiIcons.TrashFilled
        val DeleteOutline: ImageVector get() = LioraUiIcons.TrashOutline
        val Download: ImageVector get() = LioraMenuIcons.Download
        val DragHandle = Icons.Rounded.RoundedDragHandle
        val Edit: ImageVector get() = LioraMenuIcons.Edit
        val EditNote: ImageVector get() = LioraMenuIcons.EditNote
        val ErrorOutline = Icons.Rounded.RoundedErrorOutline
        val ExpandMore = Icons.Rounded.RoundedExpandMore
        val Extension = Icons.Rounded.RoundedExtension
        val Favorite: ImageVector get() = LioraUiIcons.HeartFilled
        val FavoriteBorder: ImageVector get() = LioraUiIcons.HeartOutline
        val Folder = Icons.Rounded.RoundedFolder
        val Fullscreen = Icons.Rounded.RoundedFullscreen
        val FullscreenExit = Icons.Rounded.RoundedFullscreenExit
        val Gradient = Icons.Rounded.RoundedGradient
        val GridView = Icons.Rounded.RoundedGridView
        val Image = Icons.Rounded.RoundedImage
        val Info: ImageVector get() = LioraMenuIcons.Info
        val IosShare = Icons.Rounded.RoundedIosShare
        val Language = Icons.Rounded.RoundedLanguage
        val Logout = Icons.Rounded.RoundedLogout
        val Lyrics: ImageVector get() = LioraTransportIcons.LyricsBubble
        val MoreHoriz: ImageVector get() = LioraNavIcons.MoreHorizFilled
        val MusicNote: ImageVector get() = LioraMenuIcons.MusicNote
        val NorthEast: ImageVector get() = LioraMenuIcons.NorthEast
        val NorthWest = Icons.Rounded.RoundedNorthWest
        val OndemandVideo: ImageVector get() = LioraMenuIcons.Video
        val OpenInNew = Icons.Rounded.RoundedOpenInNew
        val Person: ImageVector get() = LioraMenuIcons.Person
        val PlayArrow: ImageVector get() = LioraTransportIcons.Play
        val PlaylistPlay = Icons.Rounded.RoundedPlaylistPlay
        val QueueMusic: ImageVector get() = LioraMenuIcons.AddToQueue
        val QueuePlayNext: ImageVector get() = LioraMenuIcons.PlayNext
        val Radio: ImageVector get() = LioraNavIcons.Radio
        val Refresh: ImageVector get() = LioraSettingsTabIcons.RefreshMetadata
        val Reorder = Icons.Rounded.RoundedReorder
        val Schedule: ImageVector get() = LioraMenuIcons.Clock
        val SelectAll = Icons.Rounded.RoundedSelectAll
        val SortByAlpha: ImageVector get() = LioraMenuIcons.SortByAlpha
        val Subtitles: ImageVector get() = LioraMenuIcons.Subtitles
        val SwapHoriz: ImageVector get() = LioraMenuIcons.SwapHoriz
        val SwitchAccount = Icons.Rounded.RoundedSwitchAccount
        val ThumbUp = Icons.Rounded.RoundedThumbUp
        val Translate: ImageVector get() = LioraMenuIcons.Translate
        val Tune = Icons.Rounded.RoundedTune
        val ViewCarousel = Icons.Rounded.RoundedViewCarousel
        val VolumeDown = Icons.Rounded.RoundedVolumeDown
        val VolumeUp = Icons.Rounded.RoundedVolumeUp
    }

    /** Referencias centralizadas a iconos vectoriales/PNG de res/drawable. */
    object Res {
        val AacLogo = R.drawable.aaclogo
        val BackwardFill = R.drawable.backward_fill
        val DolbyAtmos = R.drawable.datmos
        val DolbyDigital = R.drawable.dd
        val FlacLogo = R.drawable.flaclogo
        val ForwardFill = R.drawable.forward_fill
        val Home2Bold = R.drawable.home_2_bold
        val CupertinoShuffle = R.drawable.ic_cupertino_shuffle
        val CupertinoShuffleInactive = R.drawable.ic_cupertino_shuffle_inactive
        val ListRounded = R.drawable.ic_list_rounded
        val NotificationHeartFilled = R.drawable.ic_notification_heart_filled
        val NotificationHeartOutline = R.drawable.ic_notification_heart_outline
        val NotificationLiora = R.drawable.ic_notification_liora
        val Repeat = R.drawable.ic_repeat
        val RepeatOne = R.drawable.ic_repeat_one
        val SolarHistoryBold = R.drawable.ic_solar_history_bold
        val Spotify = R.drawable.ic_spotify
        val StyleGlass = R.drawable.ic_style_glass
        val StyleMonochromatic = R.drawable.ic_style_monochromatic
        val StyleOutline = R.drawable.ic_style_outline
        val StylePredeterminado = R.drawable.ic_style_predeterminado
        val StyleSoftblue = R.drawable.ic_style_softblue
        val StyleWhite = R.drawable.ic_style_white
        val LibraryBold = R.drawable.library_bold
        val LioraLogo = R.drawable.lioralogo
        val M4aLogo = R.drawable.m4alogo
        val Mp3Logo = R.drawable.mp3logo
        val OggLogo = R.drawable.ogglogo
        val OpusLogo = R.drawable.opuslogo
        val SettingsBold = R.drawable.settings_bold
        val SolarCloseCircleBold = R.drawable.solar_close_circle_bold
        val SolarCodeSquareBold = R.drawable.solar_code_square_bold
        val SolarDatabaseBold = R.drawable.solar_database_bold
        val SolarDownloadOutline = R.drawable.solar_download_outline
        val SolarFileTextBold = R.drawable.solar_file_text_bold
        val SolarFolderOpenBold = R.drawable.solar_folder_open_bold
        val SolarGalleryWideBold = R.drawable.solar_gallery_wide_bold
        val SolarHeartBold = R.drawable.solar_heart_bold
        val SolarHeartCrackOutline = R.drawable.solar_heart_crack_outline
        val SolarHeartOutline = R.drawable.solar_heart_outline
        val SolarInfoSquareBold = R.drawable.solar_info_square_bold
        val SolarLayersBold = R.drawable.solar_layers_bold
        val SolarLibraryOutline = R.drawable.solar_library_outline
        val SolarListPlusOutline = R.drawable.solar_list_plus_outline
        val SolarMonitorBold = R.drawable.solar_monitor_bold
        val SolarMoonSleepOutline = R.drawable.solar_moon_sleep_outline
        val SolarMoonStarsBold = R.drawable.solar_moon_stars_bold
        val SolarMusicNote2Bold = R.drawable.solar_music_note_2_bold
        val SolarPalette2Bold = R.drawable.solar_palette_2_bold
        val SolarPlayNextBold = R.drawable.solar_play_next_bold
        val SolarPlayStreamBold = R.drawable.solar_play_stream_bold
        val SolarPlaylistMinimalistic2Outline = R.drawable.solar_playlist_minimalistic_2_outline
        val SolarPlaylistOutline = R.drawable.solar_playlist_outline
        val SolarPlugCircleBold = R.drawable.solar_plug_circle_bold
        val SolarRefreshBold = R.drawable.solar_refresh_bold
        val SolarSpeakerOutline = R.drawable.solar_speaker_outline
        val SolarSunBold = R.drawable.solar_sun_bold
        val SolarTextSquareBold = R.drawable.solar_text_square_bold
        val SolarUserCircleBold = R.drawable.solar_user_circle_bold
        val SolarVolumeCrossBold = R.drawable.solar_volume_cross_bold
        val WavLogo = R.drawable.wavlogo
    }
    /** Iconos del sistema Android usados en notificaciones. */
    object System {
        val Download = android.R.drawable.stat_sys_download
        val DownloadDone = android.R.drawable.stat_sys_download_done
        val Cancel = android.R.drawable.ic_menu_close_clear_cancel
    }
}

@Composable
internal fun LioraEditSquareIcon(
    tint: Color,
    modifier: Modifier = Modifier,
    size: Dp = 19.dp,
    strokeWidth: Dp = 1.65.dp,
) {
    Canvas(modifier = modifier.size(size)) {
        val stroke = strokeWidth.toPx()
        val w = this.size.width
        val h = this.size.height
        val pad = stroke * 0.6f
        val boxTop = h * 0.16f
        val boxRight = w * 0.84f
        val corner = 3.dp.toPx()

        val path = Path().apply {
            moveTo(w * 0.52f, boxTop)
            lineTo(pad + corner, boxTop)
            quadraticTo(pad, boxTop, pad, boxTop + corner)
            lineTo(pad, h - pad - corner)
            quadraticTo(pad, h - pad, pad + corner, h - pad)
            lineTo(boxRight - corner, h - pad)
            quadraticTo(boxRight, h - pad, boxRight, h - pad - corner)
            lineTo(boxRight, h * 0.48f)
        }
        drawPath(
            path = path,
            color = tint,
            style = Stroke(width = stroke, cap = StrokeCap.Round),
        )
        drawLine(
            color = tint,
            start = Offset(w * 0.46f, h * 0.54f),
            end = Offset(w - pad, pad),
            strokeWidth = stroke,
            cap = StrokeCap.Round,
        )
    }
}

@Composable
internal fun LioraFilterBarsIcon(
    tint: Color,
    modifier: Modifier = Modifier,
    size: Dp = 19.dp,
    strokeWidth: Dp = 1.8.dp,
) {
    Canvas(modifier = modifier.size(size)) {
        val stroke = strokeWidth.toPx()
        val left = this.size.width * 0.12f
        val y1 = this.size.height * 0.28f
        val y2 = this.size.height * 0.50f
        val y3 = this.size.height * 0.72f
        drawLine(tint, Offset(left, y1), Offset(this.size.width * 0.88f, y1), stroke, StrokeCap.Round)
        drawLine(tint, Offset(left, y2), Offset(this.size.width * 0.64f, y2), stroke, StrokeCap.Round)
        drawLine(tint, Offset(left, y3), Offset(this.size.width * 0.40f, y3), stroke, StrokeCap.Round)
    }
}

@Composable
internal fun LioraDragTwoBarsIcon(
    tint: Color,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier.size(width = 16.dp, height = 12.dp)) {
        val stroke = 1.6.dp.toPx()
        val topY = size.height * 0.30f
        val bottomY = size.height * 0.70f
        drawLine(tint, Offset(0f, topY), Offset(size.width, topY), stroke, StrokeCap.Round)
        drawLine(tint, Offset(0f, bottomY), Offset(size.width, bottomY), stroke, StrokeCap.Round)
    }
}

@Composable
internal fun LioraPlayNextQueueIcon(
    tint: Color,
    modifier: Modifier = Modifier,
    size: Dp = 20.dp,
) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val strokePx = w * 0.085f

        val triPath = Path().apply {
            moveTo(w * 0.07f, h * 0.20f)
            lineTo(w * 0.25f, h * 0.305f)
            lineTo(w * 0.07f, h * 0.41f)
            close()
        }
        drawPath(path = triPath, color = tint)

        val lineStartX = w * 0.34f
        val lineEndX = w * 0.92f
        listOf(h * 0.305f, h * 0.51f, h * 0.715f).forEach { y ->
            drawLine(
                color = tint,
                start = Offset(lineStartX, y),
                end = Offset(lineEndX, y),
                strokeWidth = strokePx,
                cap = StrokeCap.Round,
            )
        }
    }
}

@Composable
internal fun LioraAddToQueueIcon(
    tint: Color,
    modifier: Modifier = Modifier,
    size: Dp = 20.dp,
) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val strokePx = w * 0.085f

        val lineStartX = w * 0.34f
        val lineEndX = w * 0.92f
        listOf(h * 0.285f, h * 0.49f, h * 0.695f).forEach { y ->
            drawLine(
                color = tint,
                start = Offset(lineStartX, y),
                end = Offset(lineEndX, y),
                strokeWidth = strokePx,
                cap = StrokeCap.Round,
            )
        }

        val triPath = Path().apply {
            moveTo(w * 0.07f, h * 0.59f)
            lineTo(w * 0.25f, h * 0.695f)
            lineTo(w * 0.07f, h * 0.80f)
            close()
        }
        drawPath(path = triPath, color = tint)
    }
}

@Composable
internal fun LioraCircleDownloadIcon(
    tint: Color,
    modifier: Modifier = Modifier,
    size: Dp = 20.dp,
) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val strokePx = w * 0.075f
        val radius = (minOf(w, h) - strokePx) * 0.48f

        drawCircle(
            color = tint,
            radius = radius,
            center = Offset(w * 0.5f, h * 0.5f),
            style = Stroke(width = strokePx),
        )

        val centerX = w * 0.5f
        val topY = h * 0.29f
        val bottomY = h * 0.70f
        val headSize = w * 0.145f

        drawLine(
            color = tint,
            start = Offset(centerX, topY),
            end = Offset(centerX, bottomY),
            strokeWidth = strokePx,
            cap = StrokeCap.Round,
        )

        val headPath = Path().apply {
            moveTo(centerX - headSize, bottomY - headSize * 0.85f)
            lineTo(centerX, bottomY)
            lineTo(centerX + headSize, bottomY - headSize * 0.85f)
        }
        drawPath(
            path = headPath,
            color = tint,
            style = Stroke(
                width = strokePx,
                cap = StrokeCap.Round,
                join = StrokeJoin.Round,
            ),
        )
    }
}

@Composable
internal fun LioraPencilEditIcon(
    tint: Color,
    modifier: Modifier = Modifier,
    size: Dp = 19.dp,
) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height

        val pencilPath = Path().apply {
            moveTo(w * 0.17f, h * 0.83f)
            lineTo(w * 0.22f, h * 0.64f)
            lineTo(w * 0.67f, h * 0.19f)
            quadraticTo(w * 0.71f, h * 0.15f, w * 0.75f, h * 0.19f)
            lineTo(w * 0.81f, h * 0.25f)
            quadraticTo(w * 0.85f, h * 0.29f, w * 0.81f, h * 0.33f)
            lineTo(w * 0.36f, h * 0.78f)
            close()
        }
        drawPath(path = pencilPath, color = tint)
    }
}

@Composable
internal fun LioraTrashBinIcon(
    tint: Color,
    modifier: Modifier = Modifier,
    size: Dp = 20.dp,
) {
    Canvas(
        modifier = modifier
            .size(size)
            .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen),
    ) {
        val w = this.size.width
        val h = this.size.height
        val strokePx = w * 0.072f

        // Asa superior del bote
        drawRoundRect(
            color = tint,
            topLeft = Offset(w * 0.37f, h * 0.11f),
            size = Size(w * 0.26f, h * 0.12f),
            cornerRadius = CornerRadius(w * 0.045f, w * 0.045f),
            style = Stroke(width = strokePx),
        )

        // Tapa horizontal
        drawLine(
            color = tint,
            start = Offset(w * 0.20f, h * 0.27f),
            end = Offset(w * 0.80f, h * 0.27f),
            strokeWidth = strokePx * 1.25f,
            cap = StrokeCap.Round,
        )

        // Cuerpo principal relleno
        val bodyPath = Path().apply {
            moveTo(w * 0.25f, h * 0.33f)
            lineTo(w * 0.29f, h * 0.85f)
            quadraticTo(w * 0.30f, h * 0.90f, w * 0.35f, h * 0.90f)
            lineTo(w * 0.65f, h * 0.90f)
            quadraticTo(w * 0.70f, h * 0.90f, w * 0.71f, h * 0.85f)
            lineTo(w * 0.75f, h * 0.33f)
            close()
        }
        drawPath(path = bodyPath, color = tint)

        // Dos ranuras caladas (transparentes reales)
        val slotStroke = w * 0.055f
        drawLine(
            color = Color.Transparent,
            start = Offset(w * 0.42f, h * 0.45f),
            end = Offset(w * 0.43f, h * 0.78f),
            strokeWidth = slotStroke,
            cap = StrokeCap.Round,
            blendMode = BlendMode.Clear,
        )
        drawLine(
            color = Color.Transparent,
            start = Offset(w * 0.58f, h * 0.45f),
            end = Offset(w * 0.57f, h * 0.78f),
            strokeWidth = slotStroke,
            cap = StrokeCap.Round,
            blendMode = BlendMode.Clear,
        )
    }
}

@Composable
internal fun LioraImportPlaylistIcon(
    tint: Color,
    modifier: Modifier = Modifier,
    size: Dp = 19.dp,
    strokeWidth: Dp = 1.65.dp,
) {
    Canvas(modifier = modifier.size(size)) {
        val stroke = strokeWidth.toPx()
        val w = this.size.width
        val h = this.size.height

        // Tres líneas horizontales de playlist
        listOf(h * 0.28f, h * 0.50f, h * 0.72f).forEachIndexed { index, y ->
            val endX = if (index == 2) w * 0.52f else w * 0.78f
            drawLine(
                color = tint,
                start = Offset(w * 0.14f, y),
                end = Offset(endX, y),
                strokeWidth = stroke,
                cap = StrokeCap.Round,
            )
        }

        // Signo "+" abajo a la derecha
        val plusCenterX = w * 0.76f
        val plusCenterY = h * 0.72f
        val arm = w * 0.13f
        drawLine(
            color = tint,
            start = Offset(plusCenterX - arm, plusCenterY),
            end = Offset(plusCenterX + arm, plusCenterY),
            strokeWidth = stroke,
            cap = StrokeCap.Round,
        )
        drawLine(
            color = tint,
            start = Offset(plusCenterX, plusCenterY - arm),
            end = Offset(plusCenterX, plusCenterY + arm),
            strokeWidth = stroke,
            cap = StrokeCap.Round,
        )
    }
}

@Composable
internal fun LioraLogoIcon(
    tint: Color,
    modifier: Modifier = Modifier,
    size: Dp = 28.dp,
) {
    Canvas(modifier = modifier.size(size)) {
        drawPath(
            path = buildLioraLogoPath(this.size.width, this.size.height),
            color = tint,
        )
    }
}

/**
 * Silueta de la nota de Liora en un lienzo arbitrario.
 *
 * La comparte la intro de arranque para que el logo que vuela sea exactamente
 * el mismo dibujo que el del saludo de Inicio.
 */
internal fun buildLioraLogoPath(width: Float, height: Float): Path = Path().apply {
    val w = width
    val h = height
    // Vértice superior del mástil
    moveTo(w * 0.59f, h * 0.03f)
    // Arco superior izquierdo del mástil
    cubicTo(
        x1 = w * 0.47f, y1 = h * 0.06f,
        x2 = w * 0.40f, y2 = h * 0.15f,
        x3 = w * 0.40f, y3 = h * 0.25f,
    )
    // Pared vertical izquierda hasta la cabeza de la nota
    lineTo(w * 0.40f, h * 0.69f)
    // Curva superior e izquierda de la cabeza inclinada
    cubicTo(
        x1 = w * 0.26f, y1 = h * 0.65f,
        x2 = w * 0.125f, y2 = h * 0.72f,
        x3 = w * 0.125f, y3 = h * 0.82f,
    )
    // Base inferior de la cabeza
    cubicTo(
        x1 = w * 0.125f, y1 = h * 0.90f,
        x2 = w * 0.175f, y2 = h * 0.945f,
        x3 = w * 0.225f, y3 = h * 0.942f,
    )
    // Curva en S inferior que une la cabeza con el mástil derecho
    cubicTo(
        x1 = w * 0.35f, y1 = h * 0.935f,
        x2 = w * 0.43f, y2 = h * 0.75f,
        x3 = w * 0.588f, y3 = h * 0.688f,
    )
    // Borde vertical interno hacia la punta inferior derecha
    lineTo(w * 0.588f, h * 0.935f)
    quadraticTo(
        x1 = w * 0.592f, y1 = h * 0.952f,
        x2 = w * 0.606f, y2 = h * 0.940f,
    )
    // Arista diagonal inferior del ala derecha
    lineTo(w * 0.785f, h * 0.682f)
    // Arista diagonal superior del ala derecha
    lineTo(w * 0.59f, h * 0.39f)
    // Borde vertical derecho superior
    lineTo(w * 0.59f, h * 0.03f)
    close()
}

@Composable
internal fun LioraAutoMixIcon(
    tint: Color,
    modifier: Modifier = Modifier,
    size: Dp = 24.dp,
    secondaryAlpha: Float = 0.55f,
) {
    Canvas(
        modifier = modifier
            .size(width = size * 1.42f, height = size)
            .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen),
    ) {
        val w = this.size.width
        val h = this.size.height
        val centerY = h * 0.50f

        // 1. Anillo izquierdo (delgado, con opacidad secundaria)
        val leftStroke = h * 0.115f
        val leftRadius = (h * 0.74f - leftStroke) * 0.5f
        val leftCenter = Offset(w * 0.31f, centerY)

        drawCircle(
            color = tint.copy(alpha = tint.alpha * secondaryAlpha),
            radius = leftRadius,
            center = leftCenter,
            style = Stroke(width = leftStroke),
        )

        // 2. Disco derecho sólido (cubre la superposición con el anillo izquierdo)
        val rightOuterRadius = h * 0.39f
        val rightCenter = Offset(w * 0.68f, centerY)

        drawCircle(
            color = tint,
            radius = rightOuterRadius,
            center = rightCenter,
        )

        // 3. Agujero central calado transparente del disco derecho
        val rightInnerHoleRadius = h * 0.135f
        drawCircle(
            color = Color.Transparent,
            radius = rightInnerHoleRadius,
            center = rightCenter,
            blendMode = BlendMode.Clear,
        )
    }
}

@Composable
internal fun LioraCrossfadeIcon(
    tint: Color,
    modifier: Modifier = Modifier,
    size: Dp = 22.dp,
    secondaryAlpha: Float = 0.45f,
) {
    Canvas(modifier = modifier.size(width = size * 1.25f, height = size)) {
        val w = this.size.width
        val h = this.size.height
        val strokePx = h * 0.135f

        val startX = w * 0.14f
        val endX = w * 0.86f
        val topY = h * 0.24f
        val bottomY = h * 0.76f
        val ctrlOffset = w * 0.26f

        // 1. Curva descendente (arriba-izquierda -> abajo-derecha) con opacidad secundaria
        val descendingPath = Path().apply {
            moveTo(startX, topY)
            cubicTo(
                x1 = startX + ctrlOffset, y1 = topY,
                x2 = endX - ctrlOffset, y2 = bottomY,
                x3 = endX, y3 = bottomY,
            )
        }
        drawPath(
            path = descendingPath,
            color = tint.copy(alpha = tint.alpha * secondaryAlpha),
            style = Stroke(width = strokePx, cap = StrokeCap.Round),
        )

        // 2. Curva ascendente (abajo-izquierda -> arriba-derecha) sólida por encima
        val ascendingPath = Path().apply {
            moveTo(startX, bottomY)
            cubicTo(
                x1 = startX + ctrlOffset, y1 = bottomY,
                x2 = endX - ctrlOffset, y2 = topY,
                x3 = endX, y3 = topY,
            )
        }
        drawPath(
            path = ascendingPath,
            color = tint,
            style = Stroke(width = strokePx, cap = StrokeCap.Round),
        )
    }
}

@Composable
internal fun LioraLosslessIcon(
    tint: Color,
    modifier: Modifier = Modifier,
    size: Dp = 13.dp,
) {
    Canvas(
        modifier = modifier.size(width = size * 1.42f, height = size),
    ) {
        val h = this.size.height
        val midY = h * 0.50f
        val crestY = h * 0.05f
        val troughY = h * 0.95f
        val startX = h * 0.03f
        val waveStep = h * 0.235f
        val cutGap = h * 0.042f

        fun sampleWave(baseX: Float, t: Float): Pair<androidx.compose.ui.geometry.Offset, Float> {
            val x: Float
            val y: Float
            if (t <= 0.52f) {
                val u = t / 0.52f
                val inv = 1f - u
                val dx = 3f * inv * inv * u * 0.03f +
                        3f * inv * u * u * 0.25f +
                        u * u * u * 0.46f
                x = baseX + dx * h
                y = inv * inv * inv * midY +
                        3f * inv * inv * u * crestY +
                        3f * inv * u * u * crestY +
                        u * u * u * midY
            } else {
                val u = (t - 0.52f) / 0.48f
                val inv = 1f - u
                val dx = inv * inv * inv * 0.46f +
                        3f * inv * inv * u * 0.61f +
                        3f * inv * u * u * 0.81f +
                        u * u * u * 0.84f
                x = baseX + dx * h
                y = inv * inv * inv * midY +
                        3f * inv * inv * u * troughY +
                        3f * inv * u * u * troughY +
                        u * u * u * midY
            }

            val uThick = (kotlin.math.abs(t - 0.49f) / 0.25f).coerceIn(0f, 1f)
            val swell = 0.5f * (1f + kotlin.math.cos(kotlin.math.PI * uThick).toFloat())
            val halfWidth = h * (0.017f + 0.036f * swell)

            return androidx.compose.ui.geometry.Offset(x, y) to halfWidth
        }

        fun buildSegmentPath(
            baseX: Float,
            tStart: Float = 0f,
            tEnd: Float = 1f,
            extraPadding: Float = 0f,
            roundStart: Boolean = true,
            roundEnd: Boolean = true,
        ): Path {
            val steps = 64
            val pts = Array(steps + 1) { i ->
                val t = tStart + (tEnd - tStart) * (i.toFloat() / steps)
                sampleWave(baseX, t)
            }
            val leftEdge = ArrayList<androidx.compose.ui.geometry.Offset>(steps + 1)
            val rightEdge = ArrayList<androidx.compose.ui.geometry.Offset>(steps + 1)

            for (i in 0..steps) {
                val (p, hw) = pts[i]
                val prev = pts[(i - 1).coerceAtLeast(0)].first
                val next = pts[(i + 1).coerceAtMost(steps)].first
                val dx = next.x - prev.x
                val dy = next.y - prev.y
                val len = kotlin.math.hypot(dx, dy).coerceAtLeast(0.0001f)
                val nx = -dy / len
                val ny = dx / len
                val r = hw + extraPadding
                leftEdge.add(androidx.compose.ui.geometry.Offset(p.x + nx * r, p.y + ny * r))
                rightEdge.add(androidx.compose.ui.geometry.Offset(p.x - nx * r, p.y - ny * r))
            }

            val ribbon = Path().apply {
                moveTo(leftEdge[0].x, leftEdge[0].y)
                for (i in 1..steps) lineTo(leftEdge[i].x, leftEdge[i].y)
                for (i in steps downTo 0) lineTo(rightEdge[i].x, rightEdge[i].y)
                close()
            }

            if (roundStart) {
                val (p0, hw0) = pts.first()
                val cap0 = Path().apply {
                    addOval(androidx.compose.ui.geometry.Rect(center = p0, radius = hw0 + extraPadding))
                }
                ribbon.op(ribbon, cap0, androidx.compose.ui.graphics.PathOperation.Union)
            }
            if (roundEnd) {
                val (p1, hw1) = pts.last()
                val cap1 = Path().apply {
                    addOval(androidx.compose.ui.geometry.Rect(center = p1, radius = hw1 + extraPadding))
                }
                ribbon.op(ribbon, cap1, androidx.compose.ui.graphics.PathOperation.Union)
            }
            return ribbon
        }

        val x1 = startX
        val x2 = startX + waveStep
        val x3 = startX + waveStep * 2f

        val cutter1 = buildSegmentPath(x1, 0.05f, 0.65f, cutGap, roundStart = false, roundEnd = false)
        val cutter2Upper = buildSegmentPath(x2, 0.10f, 0.60f, cutGap, roundStart = false, roundEnd = false)
        val cutter2Lower = buildSegmentPath(x2, 0.35f, 0.85f, cutGap, roundStart = false, roundEnd = false)
        val cutter3Lower = buildSegmentPath(x3, 0.35f, 0.85f, cutGap, roundStart = false, roundEnd = false)

        val wave1Main = buildSegmentPath(x1, 0f, 0.76f, roundStart = true, roundEnd = false)
        val wave1TailR = buildSegmentPath(x1, 0.74f, 1f, roundStart = false, roundEnd = true).apply {
            op(this, cutter2Lower, androidx.compose.ui.graphics.PathOperation.Difference)
        }
        val wave2TailL = buildSegmentPath(x2, 0f, 0.28f, roundStart = true, roundEnd = false).apply {
            op(this, cutter1, androidx.compose.ui.graphics.PathOperation.Difference)
        }
        val wave2Main = buildSegmentPath(x2, 0.26f, 0.76f, roundStart = false, roundEnd = false)
        val wave2TailR = buildSegmentPath(x2, 0.74f, 1f, roundStart = false, roundEnd = true).apply {
            op(this, cutter3Lower, androidx.compose.ui.graphics.PathOperation.Difference)
        }
        val wave3TailL = buildSegmentPath(x3, 0f, 0.32f, roundStart = true, roundEnd = false).apply {
            op(this, cutter1, androidx.compose.ui.graphics.PathOperation.Difference)
            op(this, cutter2Upper, androidx.compose.ui.graphics.PathOperation.Difference)
        }
        val wave3Main = buildSegmentPath(x3, 0.30f, 1f, roundStart = false, roundEnd = true)

        drawPath(wave1Main, color = tint)
        drawPath(wave1TailR, color = tint)
        drawPath(wave2TailL, color = tint)
        drawPath(wave2Main, color = tint)
        drawPath(wave2TailR, color = tint)
        drawPath(wave3TailL, color = tint)
        drawPath(wave3Main, color = tint)
    }
}

@Composable
internal fun LioraLosslessBadge(
    tint: Color,
    modifier: Modifier = Modifier,
    size: Dp = 12.dp,
) {
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(3.5.dp),
    ) {
        LioraLosslessIcon(
            tint = tint,
            size = size,
        )
        Text(
            text = "Lossless",
            color = tint,
            fontSize = 9.5.sp,
            fontWeight = FontWeight.Normal,
            letterSpacing = (-0.15).sp,
            maxLines = 1,
            softWrap = false,
            style = androidx.compose.ui.text.TextStyle(
                platformStyle = androidx.compose.ui.text.PlatformTextStyle(
                    includeFontPadding = false
                )
            ),
        )
    }
}

@Composable
private fun LioraDrawableFormatBadge(
    @DrawableRes iconRes: Int,
    label: String,
    tint: Color,
    modifier: Modifier = Modifier,
    size: Dp = 12.dp,
) {
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(3.5.dp),
    ) {
        Icon(
            painter = painterResource(id = iconRes),
            contentDescription = label,
            tint = tint,
            modifier = Modifier.height(size),
        )
        Text(
            text = label,
            color = tint,
            fontSize = 9.5.sp,
            fontWeight = FontWeight.Normal,
            letterSpacing = (-0.15).sp,
            maxLines = 1,
            softWrap = false,
            style = androidx.compose.ui.text.TextStyle(
                platformStyle = androidx.compose.ui.text.PlatformTextStyle(
                    includeFontPadding = false
                )
            ),
        )
    }
}

@Composable
internal fun LioraOpusBadge(
    tint: Color,
    modifier: Modifier = Modifier,
    size: Dp = 12.dp,
) = LioraDrawableFormatBadge(R.drawable.opuslogo, "OPUS", tint, modifier, size)

@Composable
internal fun LioraFlacBadge(
    tint: Color,
    modifier: Modifier = Modifier,
    size: Dp = 12.dp,
) = LioraDrawableFormatBadge(R.drawable.flaclogo, "FLAC", tint, modifier, size)

@Composable
internal fun LioraMp3Badge(
    tint: Color,
    modifier: Modifier = Modifier,
    size: Dp = 12.dp,
) = LioraDrawableFormatBadge(R.drawable.mp3logo, "MP3", tint, modifier, size)

@Composable
internal fun LioraWavBadge(
    tint: Color,
    modifier: Modifier = Modifier,
    size: Dp = 12.dp,
) = LioraDrawableFormatBadge(R.drawable.wavlogo, "WAV", tint, modifier, size)

@Composable
internal fun LioraOggBadge(
    tint: Color,
    modifier: Modifier = Modifier,
    size: Dp = 12.dp,
) = LioraDrawableFormatBadge(R.drawable.ogglogo, "OGG", tint, modifier, size)

@Composable
internal fun LioraM4aBadge(
    tint: Color,
    modifier: Modifier = Modifier,
    size: Dp = 12.dp,
) = LioraDrawableFormatBadge(R.drawable.m4alogo, "M4A", tint, modifier, size)

@Composable
internal fun LioraAacBadge(
    tint: Color,
    modifier: Modifier = Modifier,
    size: Dp = 12.dp,
) = LioraDrawableFormatBadge(R.drawable.aaclogo, "AAC", tint, modifier, size)

@Composable
internal fun LioraAlacBadge(
    tint: Color,
    modifier: Modifier = Modifier,
    size: Dp = 12.dp,
) {
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(3.5.dp),
    ) {
        LioraLosslessIcon(
            tint = tint,
            size = size,
        )
        Text(
            text = "ALAC",
            color = tint,
            fontSize = 9.5.sp,
            fontWeight = FontWeight.Normal,
            letterSpacing = (-0.15).sp,
            maxLines = 1,
            softWrap = false,
            style = androidx.compose.ui.text.TextStyle(
                platformStyle = androidx.compose.ui.text.PlatformTextStyle(
                    includeFontPadding = false
                )
            ),
        )
    }
}

@Composable
internal fun AudioQualityBadgeView(
    qualityInfo: AudioStreamQualityInfo,
    tint: Color = Color.White.copy(alpha = 0.72f),
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
) {
    val badge = qualityInfo.badge
    val pillShape = RoundedCornerShape(4.dp)

    Box(
        modifier = modifier
            .height(18.dp)
            .clip(pillShape)
            .background(Color.White.copy(alpha = 0.14f))
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = 7.dp),
        contentAlignment = Alignment.Center,
    ) {
        when {
            (badge == AudioFormatBadge.DOLBY_ATMOS || badge == AudioFormatBadge.DOLBY_DIGITAL) &&
                    badge.drawableRes != null -> {
                Icon(
                    painter = painterResource(id = badge.drawableRes),
                    contentDescription = qualityInfo.formattedDetails(),
                    tint = tint,
                    modifier = Modifier.height(10.dp),
                )
            }
            else -> {
                when (badge.label.uppercase()) {
                    "OPUS" -> LioraOpusBadge(tint = tint, size = 11.dp)
                    "FLAC" -> LioraFlacBadge(tint = tint, size = 11.dp)
                    "MP3" -> LioraMp3Badge(tint = tint, size = 11.dp)
                    "WAV" -> LioraWavBadge(tint = tint, size = 11.dp)
                    "OGG" -> LioraOggBadge(tint = tint, size = 11.dp)
                    "M4A" -> LioraM4aBadge(tint = tint, size = 11.dp)
                    "AAC" -> LioraAacBadge(tint = tint, size = 11.dp)
                    "ALAC" -> LioraAlacBadge(tint = tint, size = 11.dp)
                    else -> if (badge.isLosslessWave) {
                        LioraLosslessBadge(
                            tint = tint,
                            size = 11.dp,
                        )
                    } else {
                        Text(
                            text = badge.label.uppercase(),
                            color = tint,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.4.sp,
                            maxLines = 1,
                            softWrap = false,
                            style = androidx.compose.ui.text.TextStyle(
                                platformStyle = androidx.compose.ui.text.PlatformTextStyle(
                                    includeFontPadding = false
                                )
                            )
                        )
                    }
                }
            }
        }
    }
}