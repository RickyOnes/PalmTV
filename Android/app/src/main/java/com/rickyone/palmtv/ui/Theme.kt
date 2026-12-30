package com.rickyone.palmtv.ui

import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle


object Palette {
    val Bg = Color(0xFF0A0A0A)          
    val ChannelBg = Color(0xFF0D0D0D)   
    val StatusBg = Color(0xFF101010)    
    val EpgStripBg = Color(0xFF181818)  
    val CardBg = Color(0xFF1E1E1E)      
    val DisclaimerBg = Color(0xFF161616)
    val TabTrack = Color(0xFF262626)    
    val Primary = Color(0xFF2F6BFF)     
    val OnAirRed = Color(0xFFFF3B3B)    
    val NowRed = Color(0xFFFF4444)      
    val NextGreen = Color(0xFF3DDC84)   
    

    val SelPurple = Color(0xFFA78BFA)
    val TextDim = Color(0xFF888888)
    val TextMid = Color(0xFFA8A8A8)
    val TextBright = Color(0xFFE0E0E0)
    val BorderIdle = Color(0xFF3A3A3A)
    val UnselectedTabText = Color(0xFFA8A8A8)
    val WechatGreen = Color(0xFF07C160)
    val HuaweiRed = Color(0xFFCF0A2C)
    val LinkBlue = Color(0xFF8AB4FF)
}

@Composable
fun PalmTvTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            background = Palette.Bg,
            surface = Palette.CardBg,
            primary = Palette.Primary,
            onBackground = Palette.TextBright,
            onSurface = Palette.TextBright
        ),
        content = {
            
            
            
            
            
            
            CompositionLocalProvider(
                LocalTextStyle provides TextStyle(
                    platformStyle = PlatformTextStyle(includeFontPadding = false)
                )
            ) { content() }
        }
    )
}
