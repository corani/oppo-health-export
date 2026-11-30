package java.lang.invoke;

/** Compile-time intrinsic omitted from android.jar. D8 rewrites lambdas; this is never packaged. */
public final class LambdaMetafactory {
    public static CallSite metafactory(MethodHandles.Lookup caller, String name, MethodType type,
            MethodType samType, MethodHandle implementation, MethodType instantiatedType) {
        throw new UnsupportedOperationException();
    }
}
