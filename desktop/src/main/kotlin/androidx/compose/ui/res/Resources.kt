package androidx.compose.ui.res

import android.content.res.Resources
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import com.eren.muzik.R
import java.util.concurrent.ConcurrentHashMap
import org.xml.sax.InputSource

private val resources = Resources()

@Composable
fun stringResource(id: Int): String = resources.getString(id)

@Composable
fun stringResource(id: Int, vararg args: Any?): String = resources.getString(id, *args)

@Composable
fun pluralStringResource(id: Int, count: Int, vararg args: Any?): String = resources.getQuantityString(id, count, *args)

private val names: Map<Int, String> by lazy { R.drawable::class.java.fields.filter { it.type == Int::class.java }.associate { it.getInt(null) to it.name } }
private val icons = ConcurrentHashMap<Int, ImageVector>()

/** Telefondaki vektör simgeler; dosyanın kendisi okunur. */
@Composable
fun painterResource(id: Int): Painter {
    val density = LocalDensity.current
    return rememberVectorPainter(remember(id) { icons.computeIfAbsent(id) { read(it, density) } })
}

private fun read(id: Int, density: Density): ImageVector =
    checkNotNull(Resources::class.java.getResourceAsStream("/drawable/${names.getValue(id)}.xml")).use { loadXmlImageVector(InputSource(it), density) }
