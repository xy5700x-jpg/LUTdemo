package com.example.lutdemo.core.edit

import com.example.lutdemo.core.params.Adjustments
import com.example.lutdemo.core.params.EditParams
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class EditHistoryTest {

    private fun step(label: String, exposure: Float, time: Long) =
        EditStep(label, EditParams(adjustments = Adjustments(exposure = exposure)), time)

    @Test
    fun `记录步骤并推进指针`() {
        val (steps, cursor) = EditHistory.record(emptyList(), -1, step("光效", 10f, 1000L))
        assertEquals(1, steps.size)
        assertEquals(0, cursor)
        val (steps2, cursor2) = EditHistory.record(steps, cursor, step("曲线", 20f, 2000L))
        assertEquals(2, steps2.size)
        assertEquals(1, cursor2)
        assertEquals(20f, EditHistory.current(steps2, cursor2)?.params?.adjustments?.exposure)
    }

    @Test
    fun `同名短间隔步骤合并`() {
        val (a, c1) = EditHistory.record(emptyList(), -1, step("曝光", 5f, 1000L))
        val (b, c2) = EditHistory.record(a, c1, step("曝光", 9f, 1200L))
        assertEquals(1, b.size)
        assertEquals(0, c2)
        assertEquals(9f, b[0].params.adjustments.exposure)
    }

    @Test
    fun `跳步后新记录截断后续分支`() {
        var pair = EditHistory.record(emptyList(), -1, step("A", 1f, 1000L))
        pair = EditHistory.record(pair.first, pair.second, step("B", 2f, 2000L))
        pair = EditHistory.record(pair.first, pair.second, step("C", 3f, 3000L))
        val jumped = EditHistory.jump(pair.first, 0)
        assertEquals(0, jumped)
        val (steps, cursor) = EditHistory.record(pair.first, jumped, step("D", 4f, 4000L))
        assertEquals(listOf("A", "D"), steps.map { it.label })
        assertEquals(1, cursor)
    }

    @Test
    fun `跳步不删除后续步骤且撤销重做状态正确`() {
        val steps = listOf(step("A", 1f, 1L), step("B", 2f, 2L), step("C", 3f, 3L))
        assertEquals(1, EditHistory.jump(steps, 1))
        assertEquals(3, steps.size)
        assertFalse(EditHistory.canUndo(0))
        assertTrue(EditHistory.canUndo(1))
        assertTrue(EditHistory.canRedo(steps, 1))
        assertFalse(EditHistory.canRedo(steps, 2))
    }

    @Test
    fun `工程编解码往返与坏数据容错`() {
        val project = EditHistory.projectOf(
            listOf(step("A", 10f, 1L), step("B", 20f, 2L)), 1,
            "content://photo/1", "IMG_0001.ARW", 12345L
        )
        val decoded = EditHistory.decode(EditHistory.encode(project)).getOrThrow()
        assertEquals(2, decoded.steps.size)
        assertEquals(1, decoded.cursor)
        assertEquals("IMG_0001.ARW", decoded.sourceName)
        assertEquals(20f, decoded.steps[1].params.adjustments.exposure)
        assertTrue(EditHistory.decode("not json").isFailure)
    }

    @Test
    fun `导入工程时指针与步骤数被夹取`() {
        val decoded = EditHistory.decode(
            """{"version":99,"steps":[{"label":"A"}],"cursor":88,"extra":1}"""
        ).getOrThrow()
        assertEquals(1, decoded.steps.size)
        assertEquals(0, decoded.cursor)
        assertEquals(EditProject.VERSION, decoded.version)
    }
}
