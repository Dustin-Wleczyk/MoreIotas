package ram.talia.moreiotas

import at.petrak.hexcasting.api.casting.iota.ListIota
import net.minecraft.core.component.DataComponents
import net.minecraft.world.item.ItemStack
import net.minecraft.world.item.Items
import ram.talia.moreiotas.api.casting.iota.StringIota

object BookIotas {
    @JvmStatic
    fun read(book: ItemStack): ListIota? {
        val pages = when {
            book.`is`(Items.WRITABLE_BOOK) ->
                book.get(DataComponents.WRITABLE_BOOK_CONTENT)?.pages()?.map { it.raw() }
            book.`is`(Items.WRITTEN_BOOK) ->
                book.get(DataComponents.WRITTEN_BOOK_CONTENT)?.getPages(false)?.map { it.string }
            else -> return null
        }
        return pages?.map(StringIota::make)?.let(::ListIota)
    }
}
