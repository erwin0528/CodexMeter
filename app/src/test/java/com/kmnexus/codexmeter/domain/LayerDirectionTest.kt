package com.kmnexus.codexmeter.domain

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 分層方向：domain 是最裡面那層，不能反過來依賴畫面（ui）、小工具（widget）或任何 Compose／Glance。
 * 不只看 import，也看程式裡直接寫完整套件名的地方（Kotlin 可以不 import 直接用）。
 */
class LayerDirectionTest {
    private val forbidden = listOf(
        "com.kmnexus.codexmeter.ui.",
        "com.kmnexus.codexmeter.widget.",
        "androidx.compose.",
        "androidx.glance.",
    )

    @Test
    fun `domain never reaches into ui widget or compose`() {
        val root = sourceDir("src/main/java/com/kmnexus/codexmeter/domain")
        val files = root.walkTopDown().filter { it.extension == "kt" }.toList()
        assertTrue("找不到 domain 原始碼，測試本身壞了", files.isNotEmpty())
        val offenders = files.flatMap { file ->
            file.readLines().withIndex()
                .filter { (_, line) -> !line.trimStart().startsWith("//") && !line.trimStart().startsWith("*") }
                .filter { (_, line) -> forbidden.any(line::contains) }
                .map { (index, line) -> "${file.relativeTo(root)}:${index + 1}: ${line.trim()}" }
        }
        assertTrue("domain 不能依賴外層：\n" + offenders.joinToString("\n"), offenders.isEmpty())
    }

    private fun sourceDir(path: String): File =
        listOf(File(path), File("app", path)).firstOrNull { it.isDirectory }
            ?: error("Cannot locate $path from ${File(".").absolutePath}")
}
