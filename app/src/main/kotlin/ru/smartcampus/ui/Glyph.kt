package ru.smartcampus.ui

import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import ru.smartcampus.R

@Composable
fun Glyph(name: String, size: Int = 21, tint: Color = LocalContentColor.current) {
    Icon(painterResource(iconId(name)), contentDescription = null, Modifier.size(size.dp), tint = tint)
}

// Names correspond to the Lucide symbols in the offline prototype.
private fun iconId(name: String) = when (name) {
    "ArrowDown" -> R.drawable.lucide_arrowdown
    "ArrowLeft" -> R.drawable.lucide_arrowleft
    "ArrowLeftRight" -> R.drawable.lucide_arrowleftright
    "ArrowRight" -> R.drawable.lucide_arrowright
    "ArrowUp" -> R.drawable.lucide_arrowup
    "ArrowUpRight" -> R.drawable.lucide_arrowupright
    "Bell" -> R.drawable.lucide_bell
    "BookOpen" -> R.drawable.lucide_bookopen
    "BookText" -> R.drawable.lucide_booktext
    "Building2" -> R.drawable.lucide_building2
    "Calendar" -> R.drawable.lucide_calendar
    "CalendarDays" -> R.drawable.lucide_calendardays
    "CalendarRange" -> R.drawable.lucide_calendarrange
    "Check" -> R.drawable.lucide_check
    "CheckCheck" -> R.drawable.lucide_checkcheck
    "CheckCircle2" -> R.drawable.lucide_checkcircle2
    "ChevronDown" -> R.drawable.lucide_chevrondown
    "ChevronLeft" -> R.drawable.lucide_chevronleft
    "ChevronRight" -> R.drawable.lucide_chevronright
    "ChevronUp" -> R.drawable.lucide_chevronup
    "CircleAlert" -> R.drawable.lucide_circlealert
    "CircleDot" -> R.drawable.lucide_circledot
    "Clock" -> R.drawable.lucide_clock
    "Clock3" -> R.drawable.lucide_clock3
    "Cloud" -> R.drawable.lucide_cloud
    "CloudOff" -> R.drawable.lucide_cloudoff
    "CodeXml" -> R.drawable.lucide_codexml
    "Compass" -> R.drawable.lucide_compass
    "Cross" -> R.drawable.lucide_cross
    "Database" -> R.drawable.lucide_database
    "DoorOpen" -> R.drawable.lucide_dooropen
    "Download" -> R.drawable.lucide_download
    "Ellipsis" -> R.drawable.lucide_ellipsis
    "Eye" -> R.drawable.lucide_eye
    "EyeOff" -> R.drawable.lucide_eyeoff
    "Flag" -> R.drawable.lucide_flag
    "Footprints" -> R.drawable.lucide_footprints
    "GraduationCap" -> R.drawable.lucide_graduationcap
    "History" -> R.drawable.lucide_history
    "Info" -> R.drawable.lucide_info
    "Laptop" -> R.drawable.lucide_laptop
    "Layers" -> R.drawable.lucide_layers
    "Library" -> R.drawable.lucide_library
    "ListTodo" -> R.drawable.lucide_listtodo
    "Lock" -> R.drawable.lucide_lock
    "Map" -> R.drawable.lucide_map
    "MapPin" -> R.drawable.lucide_mappin
    "Maximize2" -> R.drawable.lucide_maximize2
    "Minimize2" -> R.drawable.lucide_minimize2
    "Minus" -> R.drawable.lucide_minus
    "Moon" -> R.drawable.lucide_moon
    "Navigation" -> R.drawable.lucide_navigation
    "NavigationFilled" -> R.drawable.lucide_navigation_filled
    "Network" -> R.drawable.lucide_network
    "Orbit" -> R.drawable.lucide_orbit
    "Plus" -> R.drawable.lucide_plus
    "Puzzle" -> R.drawable.lucide_puzzle
    "RefreshCw" -> R.drawable.lucide_refreshcw
    "RotateCcw" -> R.drawable.lucide_rotateccw
    "RotateCw" -> R.drawable.lucide_rotatecw
    "School" -> R.drawable.lucide_school
    "Search" -> R.drawable.lucide_search
    "Sparkles" -> R.drawable.lucide_sparkles
    "Sun" -> R.drawable.lucide_sun
    "TriangleAlert" -> R.drawable.lucide_trianglealert
    "User" -> R.drawable.lucide_user
    "Users" -> R.drawable.lucide_users
    "Utensils" -> R.drawable.lucide_utensils
    "Wifi" -> R.drawable.lucide_wifi
    "WifiOff" -> R.drawable.lucide_wifioff
    "X" -> R.drawable.lucide_x
    else -> R.drawable.lucide_info
}
