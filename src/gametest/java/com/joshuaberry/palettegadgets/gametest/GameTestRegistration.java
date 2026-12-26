package com.joshuaberry.palettegadgets.gametest;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;
import java.util.stream.Stream;

import com.joshuaberry.palettegadgets.PaletteGadgets;

import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.FunctionGameTestInstance;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.TestData;
import net.minecraft.gametest.framework.TestEnvironmentDefinition;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.block.Rotation;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterGameTestsEvent;
import net.neoforged.neoforge.registries.RegisterEvent;

/**
 * Registers every method marked with {@link GameTest}. Minecraft wants two things for each: a function, in a registry like blocks
 * and items, and a test instance that says where and how to run that function.
 */
@EventBusSubscriber(modid = PaletteGadgets.MOD_ID)
public final class GameTestRegistration {
    private static final List<Class<?>> TESTS = List.of(ClumpingGameTests.class, CoalGeneratorGameTests.class, ExchangeGameTests.class,
            GradientGadgetGameTests.class, NetworkGameTests.class, PickingGameTests.class, PreviewGameTests.class,
            RingGadgetGameTests.class, SharedGameTests.class, UndoGameTests.class);
    private static final int MAX_TICKS = 100;

    private GameTestRegistration() {}

    @SubscribeEvent
    static void registerFunctions(RegisterEvent event) {
        event.register(Registries.TEST_FUNCTION, registry -> tests().forEach(test -> registry.register(key(test), run(test))));
    }

    @SubscribeEvent
    static void registerTests(RegisterGameTestsEvent event) {
        Holder<TestEnvironmentDefinition<?>> environment = event.registerEnvironment(id("default"));
        tests().forEach(test -> event.registerTest(key(test).identifier(), new FunctionGameTestInstance(key(test), new TestData<>(
                environment, id("empty"), MAX_TICKS, 0, true, Rotation.NONE, false, 1, 1, test.getAnnotation(GameTest.class).skyAccess(), 0))));
    }

    private static Stream<Method> tests() {
        return TESTS.stream().flatMap(type -> Stream.of(type.getDeclaredMethods())).filter(method -> method.isAnnotationPresent(GameTest.class));
    }

    private static ResourceKey<Consumer<GameTestHelper>> key(Method test) {
        String type = test.getDeclaringClass().getSimpleName().replace("GameTests", "");
        return ResourceKey.create(Registries.TEST_FUNCTION, id((type + "/" + test.getName()).toLowerCase(Locale.ROOT)));
    }

    private static Identifier id(String path) {
        return Identifier.fromNamespaceAndPath(PaletteGadgets.MOD_ID, path);
    }

    private static Consumer<GameTestHelper> run(Method test) {
        return helper -> {
            try {
                test.invoke(null, helper);
            } catch (InvocationTargetException e) { // wraps whatever the test threw, which is what Minecraft wants to see
                if (e.getCause() instanceof RuntimeException problem) {
                    throw problem;
                }
                throw new IllegalStateException(e.getCause());
            } catch (IllegalAccessException e) {
                throw new IllegalStateException(e);
            }
        };
    }
}
