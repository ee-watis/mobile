package ua.kpi.energyhousing.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import ua.kpi.energyhousing.core.auth.AuthResult
import ua.kpi.energyhousing.core.auth.AuthValidator
import ua.kpi.energyhousing.core.auth.Field
import ua.kpi.energyhousing.core.auth.PasswordStrength
import ua.kpi.energyhousing.core.auth.ResidentRepository

class AuthValidatorTest {

    @Test
    fun emptyFieldsAreRejected() {
        val r = AuthValidator.validateNotEmpty("", " ")
        assertFalse(r.isValid)
        assertEquals(setOf(Field.LOGIN, Field.PASSWORD), r.errors.keys)
    }

    @Test
    fun registrationValidation() {
        val bad = AuthValidator.validateRegistration("I", "mail@", "999", "abc", "abd")
        assertEquals(5, bad.errors.size)
        val ok = AuthValidator.validateRegistration("Іван", "ivan@ecocity.ua", "45", "Solar2026", "Solar2026")
        assertTrue(ok.isValid)
    }

    @Test
    fun passwordStrength() {
        assertEquals(PasswordStrength.WEAK, AuthValidator.passwordStrength("abc"))
        assertEquals(PasswordStrength.STRONG, AuthValidator.passwordStrength("Eco2026!x"))
    }

    @Test
    fun repositoryLoginAndRegister() {
        val repo = ResidentRepository()
        assertTrue(repo.login("12", "Eco2026!") is AuthResult.Success)
        assertTrue(repo.login("olena@ecocity.ua", "wrong") is AuthResult.Failure)
        assertTrue(repo.register("Іван", "ivan@ecocity.ua", 45, "Solar2026") is AuthResult.Success)
        assertTrue(repo.register("Петро", "petro@ecocity.ua", 45, "Solar2026") is AuthResult.Failure)
    }
}
