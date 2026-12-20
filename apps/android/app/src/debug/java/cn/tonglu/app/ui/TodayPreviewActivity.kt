package cn.tonglu.app.ui

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import cn.tonglu.app.data.CourseDto
import cn.tonglu.app.ui.home.ContextCard
import cn.tonglu.app.ui.home.rememberContextPages

/** 仅供 debug 验收，课程只在内存中，不读取或写入个人课表。 */
class TodayPreviewActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val examples = (1..7).map { weekday ->
            CourseDto("demo-$weekday", "遥感概论（示例）", "示例老师", location = "3号楼 408",
                weekday = weekday, startPeriod = 1, endPeriod = 2, startWeek = 1, endWeek = 20)
        }
        setContent {
            MaterialTheme {
                Surface(color = AppColors.CanvasOpaque) {
                    Column(Modifier.fillMaxSize().safeDrawingPadding().padding(12.dp)) {
                        Text("首页 · 示例数据", Modifier.padding(bottom = 8.dp))
                        ContextCard(rememberContextPages(examples, null, emptyList(), 42), mapAvailable = true) {}
                    }
                }
            }
        }
    }
}
