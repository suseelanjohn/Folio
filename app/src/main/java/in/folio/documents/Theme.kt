package `in`.folio.documents

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

internal val Obsidian=Color(0xFF17191C)
internal val Graphite=Color(0xFF30343B)
internal val Porcelain=Color(0xFFF7F6F2)
internal val Platinum=Color(0xFFA5ABB3)
internal val Emerald=Color(0xFF315C4C)
internal val Amber=Color(0xFF94642F)
internal val Danger=Color(0xFFA33E38)
private val Light=lightColorScheme(
    primary=Obsidian,onPrimary=Color.White,primaryContainer=Color(0xFFE8E8E4),onPrimaryContainer=Obsidian,
    secondary=Emerald,onSecondary=Color.White,secondaryContainer=Color(0xFFE4EEE8),onSecondaryContainer=Emerald,
    background=Porcelain,onBackground=Obsidian,surface=Color.White,onSurface=Obsidian,
    surfaceVariant=Color(0xFFF0EFEB),onSurfaceVariant=Color(0xFF646A70),outline=Color(0xFFBFC2C2),outlineVariant=Color(0xFFE2E1DC),
    error=Danger,errorContainer=Color(0xFFF8E8E5),onErrorContainer=Danger
)
private val Dark=darkColorScheme(
    primary=Color(0xFFEDEDE8),onPrimary=Obsidian,primaryContainer=Graphite,onPrimaryContainer=Color(0xFFF4F4F0),
    secondary=Color(0xFFA5CEB9),onSecondary=Obsidian,secondaryContainer=Color(0xFF27493E),onSecondaryContainer=Color(0xFFCDE7D8),
    background=Color(0xFF131518),onBackground=Color(0xFFEDEDE8),surface=Color(0xFF202327),onSurface=Color(0xFFEDEDE8),
    surfaceVariant=Color(0xFF2B2F33),onSurfaceVariant=Color(0xFFC2C5C7),outline=Color(0xFF777E82),outlineVariant=Color(0xFF383C3F),
    error=Color(0xFFFFB4A8),errorContainer=Color(0xFF542D2A),onErrorContainer=Color(0xFFFFDAD4)
)
private val folioType=Typography(
    headlineLarge=TextStyle(fontFamily=FontFamily.SansSerif,fontWeight=FontWeight.SemiBold,fontSize=32.sp,letterSpacing=(-1.4).sp,lineHeight=37.sp),
    headlineMedium=TextStyle(fontFamily=FontFamily.SansSerif,fontWeight=FontWeight.SemiBold,fontSize=26.sp,letterSpacing=(-0.7).sp,lineHeight=31.sp),
    titleLarge=TextStyle(fontWeight=FontWeight.SemiBold,fontSize=22.sp,letterSpacing=(-0.5).sp,lineHeight=28.sp),
    titleMedium=TextStyle(fontWeight=FontWeight.SemiBold,fontSize=17.sp,letterSpacing=(-0.3).sp,lineHeight=23.sp),
    bodyLarge=TextStyle(fontSize=15.sp,lineHeight=22.sp),
    bodyMedium=TextStyle(fontSize=14.sp,lineHeight=20.sp),
    bodySmall=TextStyle(fontSize=12.sp,lineHeight=17.sp),
    labelLarge=TextStyle(fontWeight=FontWeight.SemiBold,fontSize=14.sp,lineHeight=18.sp),
    labelSmall=TextStyle(fontWeight=FontWeight.SemiBold,fontSize=10.sp,letterSpacing=0.8.sp,lineHeight=14.sp)
)
@Composable internal fun FolioTheme(dark:Boolean=isSystemInDarkTheme(),content:@Composable ()->Unit) {
    MaterialTheme(colorScheme=if(dark)Dark else Light,typography=folioType,
        shapes=Shapes(small=RoundedCornerShape(8.dp),medium=RoundedCornerShape(12.dp),large=RoundedCornerShape(16.dp)),content=content)
}
