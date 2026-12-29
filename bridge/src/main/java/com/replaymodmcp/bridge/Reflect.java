package com.replaymodmcp.bridge;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.List;

final class Reflect {
    private Reflect() {}

    static Class<?> findClass(ClassLoader loader, String... names) {
        for (String name : names) {
            try {
                return Class.forName(name, false, loader);
            } catch (Throwable ignored) {
            }
            try {
                return Class.forName(name);
            } catch (Throwable ignored) {
            }
        }
        return null;
    }

    static Object invokeStatic(Class<?> type, String[] names, Class<?>[] params, Object... args) {
        Method method = findMethod(type, names, params);
        if (method == null) {
            return null;
        }
        try {
            method.setAccessible(true);
            return method.invoke(null, args);
        } catch (Throwable t) {
            throw wrap(t);
        }
    }

    static Object invoke(Object target, String[] names, Object... args) {
        if (target == null) {
            return null;
        }
        Class<?>[] params = new Class<?>[args.length];
        for (int i = 0; i < args.length; i++) {
            params[i] = args[i] == null ? Object.class : box(args[i].getClass());
        }
        Method method = findMethod(target.getClass(), names, params);
        if (method == null) {
            method = findMethodByArity(target.getClass(), names, args.length);
        }
        if (method == null) {
            throw new IllegalStateException("No method " + join(names) + " on " + target.getClass().getName());
        }
        try {
            method.setAccessible(true);
            return method.invoke(target, args);
        } catch (Throwable t) {
            throw wrap(t);
        }
    }

    static Object invokeOptional(Object target, String[] names, Object... args) {
        try {
            if (target == null) {
                return null;
            }
            Method method = findMethodByArity(target.getClass(), names, args.length);
            if (method == null) {
                return null;
            }
            method.setAccessible(true);
            return method.invoke(target, args);
        } catch (Throwable ignored) {
            return null;
        }
    }

    static Object getField(Object target, String... names) {
        if (target == null) {
            return null;
        }
        Field field = findField(target.getClass(), names);
        if (field == null) {
            return null;
        }
        try {
            field.setAccessible(true);
            return field.get(target);
        } catch (Throwable t) {
            throw wrap(t);
        }
    }

    static Object getStaticField(Class<?> type, String... names) {
        if (type == null) {
            return null;
        }
        Field field = findField(type, names);
        if (field == null) {
            return null;
        }
        try {
            field.setAccessible(true);
            return field.get(null);
        } catch (Throwable t) {
            throw wrap(t);
        }
    }

    static void setField(Object target, Object value, String... names) {
        Field field = findField(target.getClass(), names);
        if (field == null) {
            throw new IllegalStateException("No field " + join(names) + " on " + target.getClass().getName());
        }
        try {
            field.setAccessible(true);
            field.set(target, value);
        } catch (Throwable t) {
            throw wrap(t);
        }
    }

    static Method findMethod(Class<?> type, String[] names, Class<?>[] params) {
        Class<?> current = type;
        while (current != null) {
            for (String name : names) {
                try {
                    Method method = current.getDeclaredMethod(name, params);
                    return method;
                } catch (NoSuchMethodException ignored) {
                }
                try {
                    Method method = current.getMethod(name, params);
                    return method;
                } catch (NoSuchMethodException ignored) {
                }
            }
            current = current.getSuperclass();
        }
        return findMethodByArity(type, names, params.length);
    }

    static Method findMethodByArity(Class<?> type, String[] names, int arity) {
        List<Method> matches = new ArrayList<Method>();
        Class<?> current = type;
        while (current != null) {
            for (Method method : current.getDeclaredMethods()) {
                if (method.getParameterTypes().length != arity) {
                    continue;
                }
                for (String name : names) {
                    if (method.getName().equals(name)) {
                        matches.add(method);
                    }
                }
            }
            current = current.getSuperclass();
        }
        for (Method method : type.getMethods()) {
            if (method.getParameterTypes().length != arity) {
                continue;
            }
            for (String name : names) {
                if (method.getName().equals(name) && !matches.contains(method)) {
                    matches.add(method);
                }
            }
        }
        return matches.isEmpty() ? null : matches.get(0);
    }

    static Field findField(Class<?> type, String... names) {
        Class<?> current = type;
        while (current != null) {
            for (String name : names) {
                try {
                    return current.getDeclaredField(name);
                } catch (NoSuchFieldException ignored) {
                }
                try {
                    return current.getField(name);
                } catch (NoSuchFieldException ignored) {
                }
            }
            current = current.getSuperclass();
        }
        return null;
    }

    static boolean isStatic(Method method) {
        return Modifier.isStatic(method.getModifiers());
    }

    static RuntimeException wrap(Throwable t) {
        if (t instanceof RuntimeException) {
            return (RuntimeException) t;
        }
        if (t instanceof java.lang.reflect.InvocationTargetException && t.getCause() != null) {
            return wrap(t.getCause());
        }
        return new RuntimeException(t);
    }

    private static Class<?> box(Class<?> type) {
        if (!type.isPrimitive()) {
            return type;
        }
        if (type == int.class) return Integer.class;
        if (type == long.class) return Long.class;
        if (type == float.class) return Float.class;
        if (type == double.class) return Double.class;
        if (type == boolean.class) return Boolean.class;
        if (type == byte.class) return Byte.class;
        if (type == short.class) return Short.class;
        if (type == char.class) return Character.class;
        return type;
    }

    private static String join(String[] names) {
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < names.length; i++) {
            if (i > 0) {
                out.append('/');
            }
            out.append(names[i]);
        }
        return out.toString();
    }
}
