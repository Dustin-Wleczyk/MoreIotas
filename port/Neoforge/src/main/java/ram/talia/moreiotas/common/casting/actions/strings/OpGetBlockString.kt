package ram.talia.moreiotas.common.casting.actions.strings

import at.petrak.hexcasting.api.casting.asActionResult
import at.petrak.hexcasting.api.casting.castables.ConstMediaAction
import at.petrak.hexcasting.api.casting.eval.CastingEnvironment
import at.petrak.hexcasting.api.casting.getBlockPos
import at.petrak.hexcasting.api.casting.iota.Iota
import net.minecraft.world.level.block.entity.LecternBlockEntity
import net.minecraft.world.level.block.entity.SignBlockEntity
import ram.talia.moreiotas.BookIotas
import ram.talia.moreiotas.api.asActionResult

object OpGetBlockString : ConstMediaAction {
    override val argc = 1

    override fun execute(args: List<Iota>, env: CastingEnvironment): List<Iota> {
        val pos = args.getBlockPos(0, argc)

        env.assertVecInRange(net.minecraft.world.phys.Vec3.atCenterOf(pos))

        val blockEntity = env.world.getBlockEntity(pos)

        if (blockEntity is SignBlockEntity) {
            return blockEntity.getText(net.minecraft.world.level.block.entity.SignTextSlot.FRONT)
                .getMessages(false).joinToString("\n") { it.string }.asActionResult
        }
        if (blockEntity is LecternBlockEntity) {
            return BookIotas.read(blockEntity.book)?.let { listOf(it) } ?: null.asActionResult
        }

        return null.asActionResult
    }
}