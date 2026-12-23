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
import org.python.modules.posix.PosixModule;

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
        restoreFileNames();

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
     * Jython 2.7 encodes file names as UTF-8 when they're a 'str'. A node's folder with an accent in its name would then be
     * garbled once joined with 'unicode' or passed to Java, and a 'str' with one character per byte is refused.
     */
    private static void restoreFileNames() {
        PyType posix = PyType.fromClass(PosixModule.class);
        for (String name : new String[] { "access", "chdir", "chmod", "chown", "getcwd", "lchmod", "lchown", "link", "listdir",
                "lstat", "mkdir", "open", "readlink", "remove", "rename", "rmdir", "stat", "symlink", "unlink", "utime" }) {
            PyObject function = posix.__findattr__(name);
            if (function != null) // (some don't exist on Windows)
                posix.__setattr__(name, new FileNameFunction(name, function));
        }

        PyObject builtins = PySystemState.getDefaultBuiltins();
        for (String name : new String[] { "execfile", "open" })
            builtins.__setitem__(name, new FileNameFunction(name, builtins.__getitem__(new PyString(name))));

        PyObject environment = posix.__getattr__("environ");
        for (PyObject key : environment.asIterable())
            environment.__setitem__(key, FileNameFunction.fromJython(environment.__getitem__(key)));
    }

    /**
     * Takes file names with one character per byte as well as UTF-8, and returns any that aren't ASCII as 'unicode'.
     */
    private static class FileNameFunction extends PyBuiltinFunction {

        private static final long serialVersionUID = 1L;

        private final PyObject _original;

        FileNameFunction(String name, PyObject original) {
            super(name, null);
            _original = original;
        }

        @Override
        public PyObject __call__(PyObject[] args, String[] keywords) {
            PyObject[] converted = Stream.of(args).map(FileNameFunction::toJython).toArray(PyObject[]::new);

            PyObject result = _original.__call__(converted, keywords);
            if (result instanceof PyList) {
                PyList names = (PyList) result;
                for (int i = 0; i < names.size(); i++)
                    names.pyset(i, fromJython(names.pyget(i)));
            }
            return fromJython(result);
        }

        private static PyObject toJython(PyObject value) {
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
