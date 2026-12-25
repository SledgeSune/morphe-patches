package app.sledgesune.patches.pixiv.discovery

import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.extensions.InstructionExtensions.addInstructionsWithLabels
import app.morphe.patcher.extensions.InstructionExtensions.getInstruction
import app.morphe.patcher.extensions.InstructionExtensions.replaceInstruction
import app.morphe.patcher.patch.BytecodePatchContext
import app.morphe.patcher.util.proxy.mutableTypes.MutableMethod
import app.morphe.patcher.util.smali.ExternalLabel
import com.android.tools.smali.dexlib2.AccessFlags
import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.builder.MutableMethodImplementation
import com.android.tools.smali.dexlib2.iface.Method
import com.android.tools.smali.dexlib2.iface.instruction.FiveRegisterInstruction
import com.android.tools.smali.dexlib2.iface.instruction.Instruction
import com.android.tools.smali.dexlib2.iface.instruction.OneRegisterInstruction
import com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction
import com.android.tools.smali.dexlib2.iface.instruction.WideLiteralInstruction
import com.android.tools.smali.dexlib2.iface.reference.MethodReference
import com.android.tools.smali.dexlib2.immutable.ImmutableMethod

private const val EXTENSION = "Lapp/sledgesune/extension/pixiv"
private const val HOOKS = "$EXTENSION/DiscoveryFeedPatch;"
private const val FRAGMENT = "$EXTENSION/DiscoveryFragment;"
private const val STREET = "Ljp/pxv/android/feature/home/street/StreetFragment;"
private const val PAGER = "Landroidx/viewpager2/widget/ViewPager2;"
private const val TABS = "Lcom/google/android/material/tabs/TabLayout;"
private const val MODEL = "Ljp/pxv/android/data/common/remote/dto/PixivIllustApiModel;"
private const val HOME_BINDING =
    "getBinding()Ljp/pxv/android/feature/home/databinding/FeatureHomeFragmentHomeWithStreetBinding;"

private val Method.code: List<Instruction> get() = implementation?.instructions?.toList().orEmpty()
private val Instruction.target: String get() = (this as? ReferenceInstruction)?.reference?.toString().orEmpty()
private val Instruction.call: MethodReference? get() = (this as? ReferenceInstruction)?.reference as? MethodReference

/** The `else -> throw` of pixiv's 0..3 tab chains: a static call without arguments, followed by `return-void`. */
private fun Method.elseBranch(): Int {
    val code = code
    return code.indices.single {
        code[it].opcode == Opcode.INVOKE_STATIC && code[it].call!!.parameterTypes.isEmpty() &&
            code[it].call!!.returnType == "V" && code.getOrNull(it + 1)?.opcode == Opcode.RETURN_VOID
    }
}

/**
 * Adds a fifth tab to the home screen (`d04` in 6.203.0, `u34` in 6.207.0), after Home / Illust / Manga / Novel.
 * pixiv's code only knows 0..3, so its saved tab and its ads mapping never see the new index.
 */
internal fun BytecodePatchContext.addHomeTab() {
    val home = classDefByStrings(HOME_BINDING).single().type

    // The pager's adapter (`wi3` / `vm3`): five pages, the last one ours.
    val adapter = mutableClassDefBy(classDefBy { cls ->
        cls.methods.any { m ->
            m.name == "onBindViewHolder" && m.code.any { it.opcode == Opcode.NEW_INSTANCE && it.target == STREET }
        }
    })
    adapter.methods.add(
        MutableMethod(
            ImmutableMethod(
                adapter.type, "getItemCount", emptyList(), "I", AccessFlags.PUBLIC.value, null, null,
                MutableMethodImplementation(2),
            ),
        ).apply { addInstructions(0, "const/4 v0, 0x5\nreturn v0") },
    )
    // containsItem(id): 0 <= id < 4. Without this the adapter throws our page away.
    adapter.methods.single { it.returnType == "Z" && it.parameterTypes.map(CharSequence::toString) == listOf("J") }.apply {
        val limit = code.indexOfFirst { (it as? WideLiteralInstruction)?.wideLiteral == 4L }
        check(limit >= 0) { "Home tab count not found" }
        replaceInstruction(limit, "const-wide/16 v${(code[limit] as OneRegisterInstruction).registerA}, 0x5")
    }
    adapter.methods.single { it.name == "onBindViewHolder" && it.code.any { i -> i.target == STREET } }.apply {
        val code = code
        val street = code.indexOfFirst { it.opcode == Opcode.NEW_INSTANCE && it.target == STREET }
        val register = (code[street] as OneRegisterInstruction).registerA
        val created = getInstruction(street + 2)
        val other = elseBranch()
        replaceInstruction(other, "new-instance v$register, $FRAGMENT")
        addInstructionsWithLabels(
            other + 1,
            "invoke-direct { v$register }, $FRAGMENT-><init>()V\ngoto :created",
            ExternalLabel("created", created),
        )
    }

    // The tab names (`mm.h` / `jn.f`).
    val names = classDefBy { cls -> cls.methods.any { it.isTabNames(home) } }
    mutableClassDefBy(names).methods.single { it.isTabNames(home) }.apply {
        val code = code
        val tabs = (code.first { it.call?.definingClass == TABS } as FiveRegisterInstruction).registerC
        val named = code.indexOfLast { it.target.endsWith("Context;->getString(I)Ljava/lang/String;") } + 1
        val register = (code[named] as OneRegisterInstruction).registerA
        val ready = getInstruction(named + 1)
        val other = elseBranch()
        replaceInstruction(other, "invoke-static { v$tabs }, $HOOKS->tabTitle(Ljava/lang/Object;)Ljava/lang/String;")
        addInstructionsWithLabels(
            other + 1,
            "move-result-object v$register\ngoto :ready",
            ExternalLabel("ready", ready),
        )
    }

    // Shown tab changed (`tf1.c` / `fj1.c`): pixiv saves it, except ours.
    val callback = classDefBy { cls -> cls.methods.any { it.isPageSelected(home) } }
    mutableClassDefBy(callback).methods.single { it.isPageSelected(home) }.apply {
        val cast = code.indexOfFirst { it.opcode == Opcode.CHECK_CAST && it.target == home }
        addInstructionsWithLabels(
            cast + 1,
            """
                invoke-static { p1 }, $HOOKS->onTab(I)Z
                move-result v0
                if-nez v0, :save
                return-void
            """,
            ExternalLabel("save", getInstruction(cast + 1)),
        )
    }

    // New home screen (`ej2.invoke` / `fm2.invoke`): pixiv shows the tab it saved, or ours if you were on it.
    val observer = classDefBy { cls -> cls.methods.any { it.isTabSetup(home) } }
    mutableClassDefBy(observer).methods.single { it.isTabSetup(home) }.apply {
        val show = code.indexOfFirst { it.isShowTab() }
        val tab = (code[show] as FiveRegisterInstruction).registerD
        addInstructions(show + 1, "invoke-static { }, $HOOKS->savedTab()I\nmove-result v$tab")
        addInstructions(show, "invoke-static { v$tab }, $HOOKS->startTab(I)I\nmove-result v$tab")
    }
}

private fun Method.isTabNames(home: String) = returnType == "V" && parameterTypes.isEmpty() &&
    code.any { it.call?.definingClass == TABS } && code.any { it.opcode == Opcode.SGET_OBJECT && it.target.startsWith("$home->") }

private fun Method.isPageSelected(home: String) = returnType == "V" &&
    parameterTypes.map(CharSequence::toString) == listOf("I") &&
    code.any { it.opcode == Opcode.CHECK_CAST && it.target == home }

private fun Method.isTabSetup(home: String) =
    code.any { it.opcode == Opcode.CHECK_CAST && it.target == home } && code.any { it.isShowTab() }

/** `ViewPager2.setCurrentItem(int, boolean)` */
private fun Instruction.isShowTab() = call?.definingClass == PAGER && call!!.returnType == "V" &&
    call!!.parameterTypes.map(CharSequence::toString) == listOf("I", "Z")

/** Tells the extension which class turns the app API's works into pixiv's own (`za7` / `hj7`). */
internal fun BytecodePatchContext.findWorkConverter() {
    val converter = classDefBy { cls ->
        cls.methods.any { it.parameterTypes.map(CharSequence::toString) == listOf(MODEL) && it.returnType.startsWith("L") }
    }.type.removeSurrounding("L", ";").replace('/', '.')
    mutableClassDefBy("$EXTENSION/NativeWork;").methods.single { it.name == "converterName" }
        .addInstructions(0, "const-string v0, \"$converter\"\nreturn-object v0")
}
