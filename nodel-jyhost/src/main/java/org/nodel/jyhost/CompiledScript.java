package org.nodel.jyhost;

/*
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/.
 */

import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Arrays;

import org.python.Version;
import org.python.core.BytecodeLoader;
import org.python.core.PyCode;
import org.python.core.imp;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Compiles node scripts, keeping the result on disk so that a restart doesn't need to parse and compile them again.
 *
 * A cache file is a digest followed by the compiled class. The digest covers the Jython version, the script's source and
 * the class itself, so a changed script, an upgrade or a damaged file all lead to compiling again.
 */
class CompiledScript {

    private static final Logger s_logger = LoggerFactory.getLogger(CompiledScript.class);

    private static final int DIGEST_LENGTH = 32;

    static PyCode load(File script, File cacheDirectory) throws IOException {
        byte[] source = Files.readAllBytes(script.toPath());
        Path cache = new File(cacheDirectory, script.getName() + ".compiled").toPath();
        String name = script.getName().replaceAll("\\W", "_");

        byte[] compiled = tryRead(cache, source);
        if (compiled == null) {
            compiled = imp.compileSource(name, new ByteArrayInputStream(source), script.getAbsolutePath());
            tryWrite(cache, source, compiled);
        }

        return BytecodeLoader.makeCode(name + "$py", compiled, script.getAbsolutePath());
    }

    /**
     * (returns null if missing, out-of-date or damaged)
     */
    private static byte[] tryRead(Path cache, byte[] source) {
        if (!Files.exists(cache))
            return null;

        try {
            byte[] content = Files.readAllBytes(cache);
            if (content.length < DIGEST_LENGTH)
                return null;

            byte[] compiled = Arrays.copyOfRange(content, DIGEST_LENGTH, content.length);
            return Arrays.equals(digest(source, compiled), Arrays.copyOf(content, DIGEST_LENGTH)) ? compiled : null;

        } catch (IOException exc) {
            return null;
        }
    }

    private static void tryWrite(Path cache, byte[] source, byte[] compiled) {
        byte[] content = Arrays.copyOf(digest(source, compiled), DIGEST_LENGTH + compiled.length);
        System.arraycopy(compiled, 0, content, DIGEST_LENGTH, compiled.length);

        try {
            // never leave a partly written file in place
            Path temp = cache.resolveSibling(cache.getFileName() + ".tmp");
            Files.write(temp, content);
            Files.move(temp, cache, StandardCopyOption.REPLACE_EXISTING);

        } catch (IOException exc) {
            // only costs time on the next start
            s_logger.info("Could not cache a compiled script. {}", exc.toString());
        }
    }

    private static byte[] digest(byte[] source, byte[] compiled) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            digest.update(Version.PY_VERSION.getBytes(StandardCharsets.UTF_8));
            digest.update(source);
            return digest.digest(compiled);

        } catch (NoSuchAlgorithmException exc) {
            throw new IllegalStateException(exc); // every JVM has to provide it
        }
    }

}
