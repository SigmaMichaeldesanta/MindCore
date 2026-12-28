package com.mindcore.oss.ui.compose.components

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.Assignment
import androidx.compose.material.icons.automirrored.rounded.Label
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.AlarmAdd
import androidx.compose.material.icons.rounded.AlarmOff
import androidx.compose.material.icons.rounded.Android
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Autorenew
import androidx.compose.material.icons.rounded.CalendarToday
import androidx.compose.material.icons.rounded.Cancel
import androidx.compose.material.icons.rounded.ChatBubble
import androidx.compose.material.icons.rounded.ChatBubbleOutline
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Cloud
import androidx.compose.material.icons.rounded.CollectionsBookmark
import androidx.compose.material.icons.rounded.ConfirmationNumber
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.DateRange
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DragHandle
import androidx.compose.material.icons.rounded.DirectionsBus
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.FilterList
import androidx.compose.material.icons.rounded.Flight
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Hub
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SelectAll
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Smartphone
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.TaskAlt
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Train
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material.icons.rounded.Workspaces
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector

/**
 * Rounded Material icon catalog for MindCore.
 * Backed by Material vector icons (`Icons.Rounded.*`) for crisp scaling on Android 11+
 * with zero extra multi-megabyte font bloat.
 */
object MindCoreIcons {
    val Chat: ImageVector = Icons.Rounded.ChatBubbleOutline
    val Search: ImageVector = Icons.Rounded.Search
    val Mic: ImageVector = Icons.Rounded.Mic
    val Add: ImageVector = Icons.Rounded.Add
    val Close: ImageVector = Icons.Rounded.Close
    val AddPhotoAlternate: ImageVector = Icons.Rounded.AddPhotoAlternate
    val CreateNewFolder: ImageVector = Icons.Rounded.CreateNewFolder
    val Home: ImageVector = Icons.Rounded.Home
    val Reminder: ImageVector = Icons.Rounded.NotificationsActive
    val CollectionsBookmark: ImageVector = Icons.Rounded.CollectionsBookmark
    val Settings: ImageVector = Icons.Rounded.Settings
    val Graph3: ImageVector = Icons.Rounded.Hub
    val Link: ImageVector = Icons.Rounded.Link
    val Cloud: ImageVector = Icons.Rounded.Cloud
    val ArrowDropDown: ImageVector = Icons.Rounded.ArrowDropDown
    val Autorenew: ImageVector = Icons.Rounded.Autorenew
    val Android: ImageVector = Icons.Rounded.Android
    val Download: ImageVector = Icons.Rounded.Download
    val ArrowBack: ImageVector = Icons.AutoMirrored.Rounded.ArrowBack
    val Refresh: ImageVector = Icons.Rounded.Refresh
    val DateRange: ImageVector = Icons.Rounded.DateRange
    val Timer: ImageVector = Icons.Rounded.Timer
    val ContentCopy: ImageVector = Icons.Rounded.ContentCopy
    val Image: ImageVector = Icons.Rounded.Image
    val Visibility: ImageVector = Icons.Rounded.Visibility
    val VisibilityOff: ImageVector = Icons.Rounded.VisibilityOff

    // Utility icons
    val Folder: ImageVector = Icons.Rounded.Folder
    val Check: ImageVector = Icons.Rounded.Check
    val Share: ImageVector = Icons.Rounded.Share
    val Delete: ImageVector = Icons.Rounded.Delete
    val DragHandle: ImageVector = Icons.Rounded.DragHandle
    val ChevronRight: ImageVector = Icons.Rounded.ChevronRight
    val Info: ImageVector = Icons.Rounded.Info
    val Warning: ImageVector = Icons.Rounded.Warning
    val AutoAwesome: ImageVector = Icons.Rounded.AutoAwesome

    // Multi-select & Local AI icons
    val SelectAll: ImageVector = Icons.Rounded.SelectAll
    val CheckCircle: ImageVector = Icons.Rounded.CheckCircle
    val RadioButtonUnchecked: ImageVector = Icons.Rounded.RadioButtonUnchecked
    val Cancel: ImageVector = Icons.Rounded.Cancel
    val Memory: ImageVector = Icons.Rounded.Memory
    val Tune: ImageVector = Icons.Rounded.Tune
    val Storage: ImageVector = Icons.Rounded.Storage
    val Speed: ImageVector = Icons.Rounded.Speed
    val Psychology: ImageVector = Icons.Rounded.Psychology
    val Stop: ImageVector = Icons.Rounded.Stop

    // Additional UI icons
    val CalendarToday: ImageVector = Icons.Rounded.CalendarToday
    val Schedule: ImageVector = Icons.Rounded.Schedule
    val FilterList: ImageVector = Icons.Rounded.FilterList
    val Label: ImageVector = Icons.AutoMirrored.Rounded.Label
    val Key: ImageVector = Icons.Rounded.Key
    val Lock: ImageVector = Icons.Rounded.Lock
    val Shield: ImageVector = Icons.Rounded.Shield
    val Smartphone: ImageVector = Icons.Rounded.Smartphone
    val DarkMode: ImageVector = Icons.Rounded.DarkMode
    val LightMode: ImageVector = Icons.Rounded.LightMode
    val Palette: ImageVector = Icons.Rounded.Palette
    val TaskAlt: ImageVector = Icons.Rounded.TaskAlt
    val Assignment: ImageVector = Icons.AutoMirrored.Rounded.Assignment
    val Notifications: ImageVector = Icons.Rounded.Notifications
    val Edit: ImageVector = Icons.Rounded.Edit
    val ExpandMore: ImageVector = Icons.Rounded.ExpandMore
    val MoreVert: ImageVector = Icons.Rounded.MoreVert
    val Ticket: ImageVector = Icons.Rounded.ConfirmationNumber

    // Voice Memo, Chat, Ticket & Alarm icons
    val MicOff: ImageVector = Icons.Rounded.MicOff
    val Pause: ImageVector = Icons.Rounded.Pause
    val PlayArrow: ImageVector = Icons.Rounded.PlayArrow
    val GraphicEq: ImageVector = Icons.Rounded.GraphicEq
    val Send: ImageVector = Icons.AutoMirrored.Rounded.Send
    val Alarm: ImageVector = Icons.Rounded.Alarm
    val AlarmAdd: ImageVector = Icons.Rounded.AlarmAdd
    val AlarmOff: ImageVector = Icons.Rounded.AlarmOff
    val Flight: ImageVector = Icons.Rounded.Flight
    val Train: ImageVector = Icons.Rounded.Train
    val DirectionsBus: ImageVector = Icons.Rounded.DirectionsBus
    val ConfirmationNumber: ImageVector = Icons.Rounded.ConfirmationNumber
    val ArrowForward: ImageVector = Icons.AutoMirrored.Rounded.ArrowForward
    val ChatBubble: ImageVector = Icons.Rounded.ChatBubble
    val Workspaces: ImageVector = Icons.Rounded.Workspaces
}

@Composable
fun MindCoreIcon(
    imageVector: ImageVector,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    tint: Color = LocalContentColor.current
) {
    Icon(
        imageVector = imageVector,
        contentDescription = contentDescription,
        modifier = modifier,
        tint = tint
    )
}
