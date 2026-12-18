package cn.purelaunch

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.unit.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.semantics.*
import kotlin.math.*

val pine = Color(0xff116952)
val ink = Color(0xff183c33)
val muted = Color(0xff62746e)
val paper = Color(0xfff4f6f1)
val white = Color.White
val shape = RoundedCornerShape(24.dp)

@Composable
fun Landscape(active: Boolean, toggle: () -> Unit) {
    val sky = if (active) Color(0xffb5eddb) else Color(0xffdfeae8)
    val tint = if (active) Color(0xff08705b) else Color(0xff436866)
    Box(Modifier.fillMaxWidth().clip(shape).background(Brush.verticalGradient(
        listOf(sky, Color(0xfffff4d6))))) {
        Canvas(Modifier.matchParentSize()) {
            val w = size.width
            val h = size.height
            fun xy(x: Float, y: Float) = Offset(w*x, h*y)
            val sun = xy(.735f,.606f)
            drawCircle(Color(0x33fffdf3),h*.205f,sun)
            drawCircle(Color(0x55fffdf3),h*.161f,sun)
            drawCircle(if (active) Color(0xffffbf54) else Color(0xffffd38b),h*.12f,sun)
            fun ridge(points: List<Float>, color: Color, trees: Boolean = false) {
                val path = Path()
                path.moveTo(0f,h)
                val n = points.size - 1
                for (i in 0..360) {
                    val x = i/360f
                    val k = min(n-1,(x*n).toInt())
                    val t = (x*n-k)
                    val y = points[k] + (points[k+1]-points[k])*(1-cos(t*PI.toFloat()))/2 +
                        (sin(i*.28f)+sin(i*1.14f)*.38f+sin(i*3.1f)*.23f)*.005f
                    path.lineTo(x*w,h*y)
                    if (trees && i%4==0) {
                        val peak = h*(.028f+.076f*(sin(i*1.21f)+1)*abs(x-.52f))
                        for (a in 0..2) {
                            val b = h*y - peak*(.43f-a*.24f)
                            val d = peak*(.115f+a*.039f)
                            drawPath(Path().apply {
                                moveTo(x*w-d,b)
                                lineTo(x*w,b-peak*.57f)
                                lineTo(x*w+d,b)
                                close()
                            },color)
                        }
                    }
                }
                path.lineTo(w,h)
                path.close()
                drawPath(path,color)
            }
            ridge(listOf(.66f,.73f,.675f,.735f,.65f,.57f,.68f,.715f,.65f,.53f,.49f),tint.copy(.18f))
            ridge(listOf(.61f,.67f,.72f,.81f,.75f,.71f,.79f,.76f,.7f,.63f,.56f),tint.copy(.32f))
            ridge(listOf(.74f,.79f,.84f,.89f,.835f,.83f,.77f,.73f,.655f),tint.copy(.54f))
            ridge(listOf(.79f,.85f,.94f,.99f,1.04f,.93f,.86f,.77f),tint,true)
            ridge(listOf(.87f,.95f,1.04f,1.09f,1.05f,.99f,.89f),if (active) ink else Color(0xff2a4d49),true)
            fun swift(x: Float,y: Float,s: Float) {
                val p = xy(x,y)
                val r = s*w
                drawPath(Path().apply {
                    moveTo(p.x-r,p.y-r*.4f)
                    quadraticTo(p.x-r*.36f,p.y-r*.4f,p.x,p.y)
                    quadraticTo(p.x+r*.44f,p.y-r*.69f,p.x+r,p.y-r*.71f)
                    quadraticTo(p.x+r*.42f,p.y-r*.39f,p.x,p.y+r*.35f)
                    quadraticTo(p.x-r*.45f,p.y-r*.24f,p.x-r,p.y-r*.4f)
                },ink)
            }
            swift(.338f,.544f,.033f)
            swift(.405f,.47f,.023f)
            swift(.452f,.524f,.013f)
        }
        Column(Modifier.fillMaxWidth().padding(21.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(if (!active) "保护已暂停" else if (Protection.assisting || Protection.connected) "保护中" else "等待连接", Modifier.weight(1f),
                    fontSize = 26.sp, fontWeight = FontWeight.Bold, color = ink)
                Switch(checked = active, onCheckedChange = { toggle() },
                    modifier = Modifier.semantics { contentDescription = "保护总开关" },
                    colors = SwitchDefaults.colors(checkedTrackColor = pine, uncheckedTrackColor = Color(0xff96aaa5),
                        uncheckedBorderColor = Color.Transparent, uncheckedThumbColor = white))
            }
            Text(when {
                !active -> "打开开关，减少开屏干扰"
                Protection.connected && Protection.assisting -> "DNS 过滤与辅助跳过已开启"
                Protection.connected -> "本地 DNS 过滤已开启"
                Protection.assisting -> "辅助跳过已开启"
                else -> "正在连接服务…"
            }, fontSize = 13.sp, color = ink)
            Spacer(Modifier.height(106.dp))
        }
    }
}
