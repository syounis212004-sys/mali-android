package app.mali
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
@Composable fun MaliTheme(mode:String,palette:String,content:@Composable ()->Unit){
 val dark=when(mode){"dark"->true;"light"->false;else->isSystemInDarkTheme()}
 val accent=when(palette){"navy"->Color(0xFF244D75);"plum"->Color(0xFF69456E);else->Color(0xFF176A50)}
 val onDark=when(palette){"navy"->Color(0xFFB0D4FB);"plum"->Color(0xFFE8BCE8);else->Color(0xFFA5E0C0)}
 val scheme=if(dark)darkColorScheme(primary=onDark,onPrimary=Color(0xFF112C23),primaryContainer=accent,onPrimaryContainer=Color.White,surface=Color(0xFF141B18),background=Color(0xFF101713),surfaceVariant=Color(0xFF25342C),onSurfaceVariant=Color(0xFFC2CEC5),secondary=Color(0xFFD9DDAA))else lightColorScheme(primary=accent,onPrimary=Color.White,primaryContainer=Color(0xFFDDECE2),onPrimaryContainer=Color(0xFF103F2C),surface=Color(0xFFFDFEFA),background=Color(0xFFF4F6F0),surfaceVariant=Color(0xFFE5EBE4),onSurfaceVariant=Color(0xFF435047),secondary=Color(0xFF606C36))
 MaterialTheme(colorScheme=scheme,content=content)
}
