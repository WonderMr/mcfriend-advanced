package net.donila.friend.alive.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

class AddressTest {
    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
        "Боря, где мы?|где мы?", "боря где мы|где мы", "Боря! Иди сюда|Иди сюда", "@Боря что делаешь|что делаешь", "Borya: what do you see?|what do you see?",
        "где мы, Боря?|где мы?", "привет Боря!|привет!", "пока, боря|пока", "Boria, ¿dónde estamos?|¿dónde estamos?", "hola Boria|hola",
        "Я построил тут дом. Боря, где мы?|Я построил тут дом. где мы?", "Слушай, Боря, а что вчера было?|Слушай, а что вчера было?",
        "БОРЯ!!!|Боря", "Боря|Боря", "Борь, ты где?|ты где?", "¡Boria, ayúdame!|ayúdame!", "¿Boria, dónde estamos?|dónde estamos?", "¡Boria!|Боря",
        "Привет Боря, мне страшно дома|Привет мне страшно дома", "Привет, Боря, как дела|Привет, как дела", "hey Borya where are we|hey where are we", "buenos dias Boria donde estamos|buenos dias donde estamos", "sí Boria vamos|sí vamos", "si, Boria, vamos|si, vamos", "¡Hola! ¿Boria, dónde estás?|¡Hola! dónde estás?"})
    void hearsWhatIsSaidToHim(String message, String question) {
        assertEquals(question, Address.question(message, null));
    }

    @ParameterizedTest
    @ValueSource(strings = {"где мы?", "это Боря", "меня зовут Боря", "This is Borya", "я уборял дом", "Борялка упала", "у Бори синий ошейник", "", "мой кот Боря, он рыжий", "¿", "si Boria duerme no hagas ruido"})
    void leavesOtherTalkAlone(String message) {
        assertNull(Address.question(message, null));
    }

    @Test
    void answersToANameOfHisOwn() {
        assertEquals("где мы?", Address.question("Мурзик (младший), где мы?", "Мурзик (младший)"));
        assertEquals("где мы?", Address.question("Боря, где мы?", "Мурзик"));
        assertNull(Address.question("Мурзик, где мы?", null));
    }
}
