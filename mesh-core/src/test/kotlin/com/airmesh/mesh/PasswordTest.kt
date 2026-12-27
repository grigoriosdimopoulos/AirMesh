package com.airmesh.mesh

import kotlin.test.Test
import kotlin.test.assertEquals

class PasswordTest {
    private fun assertStrength(expected: Strength, vararg passwords: String, name: String = "Νίκος") =
        assertEquals(passwords.associateWith { expected }, passwords.associateWith { Password.strength(it, name) })

    @Test
    fun `eight characters are the least`() {
        assertStrength(Strength.SHORT, "", "abc", "x7#Kq!9", "   abc     ")
        assertEquals(false, Strength.SHORT.isEnough || Strength.WEAK.isEnough)
        assertEquals(true, Strength.FAIR.isEnough && Strength.EXCELLENT.isEnough)
    }

    @Test
    fun `what somebody would try first is refused`() = assertStrength(
        Strength.WEAK,
        "12345678", "00000000", "password", "Password1!", "qwertyuiop", "abcdefgh", "ασδφγηξκλ", "abababab", "19841984",
        "nikosnikos", "Νίκος2004", "nikos1234", "Γιώργος1995", "giwrgos95", "kalimera1", "Καλημέρα1", "σαγαπώ123", "olympiakos7",
        "maria2010!", "agapimou1", "ellada2004", "iloveyou2", "P@ssw0rd", "123456789012", "15081995", "6971234567", "βαρκουλα",
    )

    @Test
    fun `the own name is a bad password`() {
        assertStrength(Strength.WEAK, "Zarkadoula1", "ζαρκαδουλα12", name = "Ζαρκαδούλα")
        assertStrength(Strength.FAIR, "Zarkadoula1", "ζαρκαδουλα12", name = "Νίκος")
    }

    @Test
    fun `longer and less usual is better`() {
        assertStrength(Strength.FAIR, "sunflower7", "τραπεζι κοκκινο", "Βαρκούλα 42", "rtx9k2lm")
        assertStrength(Strength.STRONG, "τρία πουλάκια κάθονταν", "x7#Kq!9f")
        assertStrength(Strength.EXCELLENT, "correct horse battery staple", "xK9#mQ2\$vL5p", "μέλι, καρύδια 73 και γαλάζια βάρκα")
    }
}
