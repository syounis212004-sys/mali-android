package app.mali
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
@Composable fun MaliTheme(mode:String,palette:String,fontStyle:String,content:@Composable ()->Unit){
 val dark=when(mode){"dark"->true;"light"->false;else->isSystemInDarkTheme()}
 val accent=when(palette){"navy"->Color(0xFF244D75);"plum"->Color(0xFF69456E);"gold"->Color(0xFF755B20);"ocean"->Color(0xFF075D69);"charcoal"->Color(0xFF404B50);else->Color(0xFF176A50)}
 val onDark=when(palette){"navy"->Color(0xFFB0D4FB);"plum"->Color(0xFFE8BCE8);"gold"->Color(0xFFF1D28A);"ocean"->Color(0xFF9DE4E9);"charcoal"->Color(0xFFD2E1E5);else->Color(0xFFA5E0C0)}
 val scheme=if(dark)darkColorScheme(primary=onDark,onPrimary=Color(0xFF112C23),primaryContainer=accent,onPrimaryContainer=Color.White,surface=Color(0xFF141B18),background=Color(0xFF101713),surfaceVariant=Color(0xFF25342C),onSurfaceVariant=Color(0xFFC2CEC5),secondary=Color(0xFFD9DDAA))else lightColorScheme(primary=accent,onPrimary=Color.White,primaryContainer=Color(0xFFDDECE2),onPrimaryContainer=Color(0xFF103F2C),surface=Color(0xFFFDFEFA),background=Color(0xFFF4F6F0),surfaceVariant=Color(0xFFE5EBE4),onSurfaceVariant=Color(0xFF435047),secondary=Color(0xFF606C36))
 val font=when(fontStyle){
  "cairo"->androidx.compose.ui.text.font.FontFamily(androidx.compose.ui.text.font.Font(R.font.cairo))
  "noto"->androidx.compose.ui.text.font.FontFamily(androidx.compose.ui.text.font.Font(R.font.noto_sans_arabic))
  "serif"->androidx.compose.ui.text.font.FontFamily.Serif
  else->androidx.compose.ui.text.font.FontFamily.SansSerif
 }
 val base=Typography()
 val typography=base.copy(displaySmall=base.displaySmall.copy(fontFamily=font),headlineLarge=base.headlineLarge.copy(fontFamily=font),headlineMedium=base.headlineMedium.copy(fontFamily=font),headlineSmall=base.headlineSmall.copy(fontFamily=font),titleLarge=base.titleLarge.copy(fontFamily=font),titleMedium=base.titleMedium.copy(fontFamily=font),bodyLarge=base.bodyLarge.copy(fontFamily=font),bodyMedium=base.bodyMedium.copy(fontFamily=font),bodySmall=base.bodySmall.copy(fontFamily=font),labelLarge=base.labelLarge.copy(fontFamily=font),labelMedium=base.labelMedium.copy(fontFamily=font),labelSmall=base.labelSmall.copy(fontFamily=font))
 MaterialTheme(colorScheme=scheme,typography=typography,content=content)
}
