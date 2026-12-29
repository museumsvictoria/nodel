package org.nodel.jyhost;

/*
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/.
 */

import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;

import org.python.core.ClasspathPyImporter;
import org.python.core.Py;
import org.python.core.PyBaseCode;
import org.python.core.PyList;
import org.python.core.PyObject;
import org.python.core.PyString;
import org.python.core.PySystemState;
import org.python.core.imp;

/**
 * Imports the standard library from the class path like Jython's own importer does, except that nodes share the compiled
 * code instead of each loading (and the JVM optimising) a copy of it. Compiled code holds no state, so every node still
 * gets modules of its own.
 *
 * (public, including its methods, because Jython calls it by reflection)
 */
public class SharedLibraryImporter extends PyObject {

    private static final long serialVersionUID = 1L;

    /**
     * The 'sys.path' entry this importer handles.
     */
    public static final String LIBRARY_PATH = ClasspathPyImporter.PYCLASSPATH_PREFIX + "Lib/";

    /**
     * Code by module name, empty if the library has no such module. It lives inside the JAR, so never changes.
     */
    private static final ConcurrentMap<String, Optional<PyBaseCode>> s_modules = new ConcurrentHashMap<>();

    /**
     * Jython's importer, which modules refer to as their '__loader__' (used to look up source code and data)
     */
    private final PyObject _loader = ClasspathPyImporter.TYPE.__call__(new PyString(LIBRARY_PATH));

    /**
     * Makes this the importer for the library, in place of Jython's importer for the JAR file. That one compares time
     * stamps that carry no time zone, so east of the UK it would discard the precompiled library and compile it from
     * source. It would also read, and keep, the directory of the whole JAR.
     *
     * (goes directly into the cache because creating an interpreter can already have put an importer there)
     */
    static void install(PySystemState systemState) {
        PyList path = systemState.path;
        for (int i = 0; i < path.size(); i++) {
            // (entries are encoded, so only match once decoded if the JAR's folder has an accented name, for example)
            if (Py.fileSystemDecode(path.pyget(i)).equals(Py.getJarFileName() + "/Lib"))
                path.pyset(i, new PyString(LIBRARY_PATH));
        }

        systemState.path_importer_cache.__setitem__(new PyString(LIBRARY_PATH), new SharedLibraryImporter());
    }

    public PyObject find_module(String name) {
        return find_module(name, Py.None);
    }

    public PyObject find_module(String name, PyObject path) {
        return lookup(name).isPresent() ? this : Py.None;
    }

    public PyObject load_module(String name) {
        PyBaseCode code = lookup(name).orElseThrow(() -> Py.ImportError("No module named " + name));

        // both must be present before the code runs
        PyObject dict = imp.addModule(name).__dict__;
        dict.__setitem__("__loader__", _loader);
        if (code.co_filename.contains("/__init__"))
            dict.__setitem__("__path__", new PyList(new PyObject[] { new PyString(LIBRARY_PATH) }));

        PyObject module = imp.createFromCode(name, code, code.co_filename);
        Python25Compatibility.apply(name, module);
        return module;
    }

    private Optional<PyBaseCode> lookup(String name) {
        return s_modules.computeIfAbsent(name, key -> {
            // the code outlives this node, so don't let it hold on to the node's class loader
            PySystemState nodeState = Py.getSystemState();
            Py.setSystemState(Py.defaultSystemState);
            try {
                PyObject pyName = new PyString(key);
                if (_loader.invoke("find_module", pyName) == Py.None)
                    return Optional.empty();

                return Optional.of((PyBaseCode) _loader.invoke("get_code", pyName));
            } finally {
                Py.setSystemState(nodeState);
            }
        });
    }

}
