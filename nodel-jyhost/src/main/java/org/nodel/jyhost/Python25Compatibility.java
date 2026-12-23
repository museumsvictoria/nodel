package org.nodel.jyhost;

/*
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/.
 */

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.LinkedList;
import java.util.Map;
import java.util.Set;
import java.util.TimeZone;
import java.util.TreeMap;
import java.util.stream.Stream;

import org.python.core.Py;
import org.python.core.PyBuiltinFunction;
import org.python.core.PyBuiltinFunctionNarrow;
import org.python.core.PyBuiltinMethodNarrow;
import org.python.core.PyException;
import org.python.core.PyList;
import org.python.core.PyObject;
import org.python.core.PyReflectedFunction;
import org.python.core.PyString;
import org.python.core.PySystemState;
import org.python.core.PyTuple;
import org.python.core.PyType;
import org.python.core.PyUnicode;
import org.python.core.codecs.CodecState;
import org.python.core.imp;
import org.python.modules.binascii;
import org.python.modules.posix.PosixModule;
import org.python.modules.time.Time;

/**
 * Keeps recipes written for Jython 2.5 working where 2.7 behaves differently.
 */
class Python25Compatibility {

    private static final String ENCODING = "latin-1";

    /**
     * Applies to every node because Jython shares its Java types between interpreters. Needs to be called once, after
     * Jython has been initialised.
     */
    static void install() {
        restoreMaps();
        restoreComparisons();
        restoreText();
        restoreBinary();

        // on Windows, 'os' used to load this so 'import os, java' was enough to use 'java.io.File'
        PySystemState.add_package("java.io");

        // returns what happened and, for a list, takes an index if given a number
        for (Class<?> type : new Class<?>[] { ArrayList.class, LinkedList.class, HashSet.class, LinkedHashSet.class })
            restoreMethod(type, "remove");

        // returns a Java collection, so has its methods (e.g. 'size')
        for (Class<?> type : new Class<?>[] { HashMap.class, LinkedHashMap.class, TreeMap.class })
            restoreMethod(type, "values");
    }

    /**
     * JSON objects, parameters and action arguments are all Java maps. A key they don't have is 'None', which recipes
     * depend on for optional fields, instead of a 'KeyError'.
     */
    private static void restoreMaps() {
        PyType type = PyType.fromClass(Map.class);

        type.addMethod(new PyBuiltinMethodNarrow("__getitem__", 1) {
            @Override
            public PyObject __call__(PyObject key) {
                return Py.java2py(map(self).get(key.__tojava__(Object.class)));
            }
        });

        type.addMethod(new PyBuiltinMethodNarrow("__delitem__", 1) {
            @Override
            public PyObject __call__(PyObject key) {
                map(self).remove(key.__tojava__(Object.class));
                return Py.None;
            }
        });

        // {key=value}
        type.addMethod(new PyBuiltinMethodNarrow("__repr__", 0) {
            @Override
            public PyObject __call__() {
                return Py.newStringOrUnicode(map(self).toString());
            }
        });
    }

    /**
     * Jython 2.7 only compares Java maps and sets with others of their kind, and fails with anything else, even 'None'. It
     * also can't hash a Java set. Without its methods, Python's default comparison and Java's hash code apply.
     */
    private static void restoreComparisons() {
        for (String name : new String[] { "__lt__", "__le__", "__gt__", "__ge__" }) {
            PyType.fromClass(Map.class).__delattr__(name);
            PyType.fromClass(Set.class).__delattr__(name);
        }

        PyType.fromClass(Set.class).__delattr__("__cmp__");
        PyType.fromClass(Set.class).__delattr__("__hash__");
    }

    private static Map<?, ?> map(PyObject self) {
        return (Map<?, ?>) self.__tojava__(Map.class);
    }

    /**
     * Restores a Java method that Jython 2.7 replaces with Python's version.
     */
    private static void restoreMethod(Class<?> type, String name) {
        Method[] methods = Stream.of(type.getMethods())
                .filter(method -> method.getName().equals(name) && !method.isBridge())
                .toArray(Method[]::new);

        PyType.fromClass(type).__setattr__(name, new PyReflectedFunction(methods));
    }

    /**
     * Jython 2.7 encodes file names and formatted times as UTF-8 when they're a 'str'. A node's folder with an accent in
     * its name would then be garbled once joined with 'unicode' or passed to Java, and a 'str' with one character per byte
     * is refused.
     */
    private static void restoreText() {
        PyType posix = PyType.fromClass(PosixModule.class);

        // a blank name is the current folder, e.g. what 'os.path.dirname' returns for a file in it
        for (String name : new String[] { "access", "chdir", "listdir", "lstat", "stat" })
            posix.__setattr__(name, new TextFunction(name, posix.__getattr__(name), "."));

        for (String name : new String[] { "chmod", "chown", "getcwd", "lchmod", "lchown", "link", "mkdir", "open", "readlink",
                "remove", "rename", "rmdir", "symlink", "unlink", "utime" }) {
            PyObject function = posix.__findattr__(name);
            if (function != null) // (some don't exist on Windows)
                posix.__setattr__(name, new TextFunction(name, function, ""));
        }

        PyType time = PyType.fromClass(Time.class);
        time.__setattr__("strftime", new TextFunction("strftime", time.__getattr__("strftime"), ""));

        PyObject builtins = PySystemState.getDefaultBuiltins();
        for (String name : new String[] { "execfile", "open" })
            builtins.__setitem__(name, new TextFunction(name, builtins.__getitem__(new PyString(name)), ""));

        PyObject environment = posix.__getattr__("environ");
        for (PyObject key : environment.asIterable())
            environment.__setitem__(key, TextFunction.fromJython(environment.__getitem__(key)));
    }

    /**
     * Takes text with one character per byte as well as UTF-8, and returns any that isn't ASCII as 'unicode'.
     */
    private static class TextFunction extends PyBuiltinFunction {

        private static final long serialVersionUID = 1L;

        private final PyObject _original;

        private final PyString _blank;

        /**
         * @param blank what to pass on for blank text
         */
        TextFunction(String name, PyObject original, String blank) {
            super(name, null);
            _original = original;
            _blank = new PyString(blank);
        }

        @Override
        public PyObject __call__(PyObject[] args, String[] keywords) {
            PyObject[] converted = Stream.of(args).map(this::toJython).toArray(PyObject[]::new);

            PyObject result = _original.__call__(converted, keywords);
            if (result instanceof PyList) {
                PyList names = (PyList) result;
                for (int i = 0; i < names.size(); i++)
                    names.pyset(i, fromJython(names.pyget(i)));
            }
            return fromJython(result);
        }

        private PyObject toJython(PyObject value) {
            if (value instanceof PyString && value.__len__() == 0)
                return _blank;

            return isUTF8(value) ? value : new PyUnicode(value.toString());
        }

        static PyObject fromJython(PyObject value) {
            return value.getClass() == PyString.class && isUTF8(value) ? Py.newStringOrUnicode(Py.fileSystemDecode(value)) : value;
        }

        /**
         * (includes ASCII and anything that isn't a 'str')
         */
        private static boolean isUTF8(PyObject value) {
            if (value.getClass() != PyString.class)
                return true;

            try {
                Py.fileSystemDecode(value);
                return true;
            } catch (PyException exc) {
                return false;
            }
        }

    }

    /**
     * Text from a UDP device can have characters that don't fit in a byte. These functions fail with it since Jython 2.7,
     * so simply logging the data as hex would stop a callback.
     */
    private static void restoreBinary() {
        PyType type = PyType.fromClass(binascii.class);
        for (String name : new String[] { "b2a_base64", "b2a_hex", "crc32", "hexlify" })
            type.__setattr__(name, new BinaryFunction(name, type.__getattr__(name)));
    }

    /**
     * Takes 'unicode' as one byte per character, dropping any higher bits.
     */
    private static class BinaryFunction extends PyBuiltinFunction {

        private static final long serialVersionUID = 1L;

        private final PyObject _original;

        BinaryFunction(String name, PyObject original) {
            super(name, null);
            _original = original;
        }

        @Override
        public PyObject __call__(PyObject[] args, String[] keywords) {
            return _original.__call__(Stream.of(args).map(BinaryFunction::toBytes).toArray(PyObject[]::new), keywords);
        }

        private static PyObject toBytes(PyObject value) {
            if (!(value instanceof PyUnicode))
                return value;

            char[] chars = value.toString().toCharArray();
            for (int i = 0; i < chars.length; i++)
                chars[i] &= 0xff;
            return new PyString(new String(chars));
        }

    }

    /**
     * Adjusts a library module that a node has just loaded.
     */
    static void apply(String name, PyObject module) {
        if (name.equals("datetime"))
            // dates given to Java, e.g. as JSON, are in local time unless they carry a time zone
            module.__setattr__("_utc_timezone", Py.java2py(TimeZone.getDefault()));

        else if (name.equals("_strptime"))
            module.__setattr__("_strptime", new ParseTimeFunction(module.__getattr__("_strptime")));

        else if (name.equals("zlib"))
            module.__setattr__("compress", new BinaryFunction("compress", module.__getattr__("compress")));
    }

    /**
     * Ignores any text after the time, e.g. fractions of a second, and uses 1970 instead of 1900 if there's no year.
     */
    private static class ParseTimeFunction extends PyBuiltinFunction {

        private static final long serialVersionUID = 1L;

        private static final String UNCONVERTED = "unconverted data remains: ";

        private final PyObject _original;

        ParseTimeFunction(PyObject original) {
            super("_strptime", null);
            _original = original;
        }

        @Override
        public PyObject __call__(PyObject[] args, String[] keywords) {
            if (args.length != 2 || keywords.length > 0)
                return _original.__call__(args, keywords);

            PyObject text = args[0];
            PyObject format = args[1];

            PyObject result;
            try {
                result = _original.__call__(text, format);
            } catch (PyException exc) {
                if (!exc.match(Py.ValueError))
                    throw exc;

                String message = exc.value.__getattr__("args").__getitem__(0).toString();
                if (!message.startsWith(UNCONVERTED))
                    throw exc;

                int remaining = message.length() - UNCONVERTED.length();
                text = text.__getslice__(Py.Zero, Py.newInteger(text.__len__() - remaining));
                result = _original.__call__(text, format);
            }

            if (Stream.of("%y", "%Y", "%c", "%x").anyMatch(format.toString()::contains))
                return result;

            try {
                return _original.__call__(text._add(new PyString(" 1970")), format._add(new PyString(" %Y")));
            } catch (PyException exc) {
                return result; // 29 February, which 1970 doesn't have
            }
        }

    }

    /**
     * Makes 'str' and 'unicode' interchangeable with one character per byte, instead of only for ASCII. Otherwise data
     * from a device never equals a literal like '\xaa' and can't be hex-encoded.
     *
     * (must be called with 'systemState' as the current one)
     */
    static void apply(PySystemState systemState) {
        CodecState codecs = systemState.getCodecState();
        if (codecs.getDefaultEncoding().equals(ENCODING))
            return;

        PyObject encodings = imp.importName("encodings", false);
        PyObject codec = encodings.__getattr__("search_function").__call__(new PyString(ENCODING));
        encodings.__getattr__("_cache").__setitem__(new PyString(ENCODING), new FastCodec(codec));

        codecs.setDefaultEncoding(ENCODING);
    }

    /**
     * Jython looks up and calls the codec every time it compares or joins a 'str' and 'unicode'. Its own entry is a
     * Python subclass of 'tuple' with functions called by reflection, which makes that several times slower.
     */
    private static class FastCodec extends FastTuple {

        private static final long serialVersionUID = 1L;

        private final PyObject _original;

        FastCodec(PyObject original) {
            super(original.__getitem__(0), new Decoder(original.__getitem__(1)), original.__getitem__(2), original.__getitem__(3));
            _original = original;
        }

        /**
         * (e.g. 'streamreader')
         */
        @Override
        public PyObject __findattr_ex__(String name) {
            PyObject result = super.__findattr_ex__(name);
            return result != null ? result : _original.__findattr_ex__(name);
        }

    }

    private static class Decoder extends PyBuiltinFunctionNarrow {

        private static final long serialVersionUID = 1L;

        private final PyObject _original;

        Decoder(PyObject original) {
            super("latin_1_decode", 1, 2, null);
            _original = original;
        }

        @Override
        public PyObject __call__(PyObject data) {
            return __call__(data, Py.None);
        }

        @Override
        public PyObject __call__(PyObject data, PyObject errors) {
            if (data.getClass() != PyString.class)
                return _original.__call__(data, errors);

            // (can't fail)
            String text = data.toString();
            return new FastTuple(new PyUnicode(text, true), Py.newInteger(text.length()));
        }

    }

    /**
     * A tuple that gives Java code its elements directly.
     */
    private static class FastTuple extends PyTuple {

        private static final long serialVersionUID = 1L;

        private final PyObject[] _elements;

        FastTuple(PyObject... elements) {
            super(elements);
            _elements = elements;
        }

        @Override
        public PyObject __getitem__(int index) {
            return index >= 0 && index < _elements.length ? _elements[index] : super.__getitem__(index);
        }

    }

}
