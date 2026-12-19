package com.botree.common.query;

import jakarta.xml.bind.JAXBContext;
import jakarta.xml.bind.Unmarshaller;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.File;
import java.io.StringReader;
import java.nio.file.Files;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/**
 * Shared XML-query loader used by both monitoring-agent and monitoring-admin.
 *
 * Layout the loader understands:
 * <pre>
 *   &lt;baseFolder&gt;/
 *   ├── queries.xml              <- base, applies to all clients
 *   ├── &lt;any-other&gt;.xml <- also base, concatenated
 *   └── overrides/
 *       ├── zydus/
 *       │   ├── queries.xml      <- ZYDUS overrides (any filename inside)
 *       │   └── extras.xml
 *       └── sunpharma/
 *           └── queries.xml
 * </pre>
 *
 * Resolution:
 *   1. load every *.xml in {@code baseFolder} (the {@code overrides} subfolder is ignored).
 *   2. if {@code clientCode} is non-blank, load every *.xml in
 *      {@code baseFolder/overrides/<clientCode>/} (case-insensitive).
 *      Any &lt;query&gt;&lt;name&gt; here REPLACES the base entry of the
 *      same name; new names are appended; unmentioned base queries remain.
 */
public final class XmlQueryLoader {

    private static final Logger LOG = LoggerFactory.getLogger(XmlQueryLoader.class);
    private static final String OVERRIDES_DIR = "overrides";

    private XmlQueryLoader() {}

    public static Map<String, String> load(String baseFolderPath, String clientCode) {
        Map<String, String> out = new HashMap<>();
        File base = new File(baseFolderPath);
        if (!base.isDirectory()) {
            LOG.warn("XmlQueryLoader: base folder '{}' is missing", baseFolderPath);
            return out;
        }

        int baseFiles = 0;
        for (File f : listXml(base)) {
            loadInto(f, out, false);
            baseFiles++;
        }

        int overrideFiles = 0;
        File overrideDir = resolveOverrideDir(base, clientCode);
        if (overrideDir != null) {
            for (File f : listXml(overrideDir)) {
                loadInto(f, out, true);
                overrideFiles++;
            }
        }

        LOG.info("XmlQueryLoader [{}]: {} base file(s), {} override file(s) for client='{}' ({} queries)",
                baseFolderPath, baseFiles, overrideFiles, clientCode, out.size());
        return out;
    }

    /** Case-insensitive lookup of overrides/<clientCode>/ as a directory. */
    private static File resolveOverrideDir(File base, String clientCode) {
        if (clientCode == null || clientCode.isBlank()) return null;
        File overrides = new File(base, OVERRIDES_DIR);
        if (!overrides.isDirectory()) return null;
        String want = clientCode.toLowerCase(Locale.ROOT);
        File[] subs = overrides.listFiles(File::isDirectory);
        if (subs == null) return null;
        for (File sub : subs) {
            if (sub.getName().toLowerCase(Locale.ROOT).equals(want)) return sub;
        }
        return null;
    }

    private static File[] listXml(File dir) {
        File[] arr = dir.listFiles(f ->
                f.isFile() && f.getName().toLowerCase(Locale.ROOT).endsWith(".xml"));
        return arr == null ? new File[0] : arr;
    }

    private static void loadInto(File file, Map<String, String> out, boolean isOverride) {
        try {
            String xml = new String(Files.readAllBytes(file.toPath()));
            Unmarshaller u = JAXBContext.newInstance(QueriesDTO.class).createUnmarshaller();
            QueriesDTO parsed = (QueriesDTO) u.unmarshal(new StringReader(xml));
            if (parsed.getQueries() == null) return;
            for (QueryDTO q : parsed.getQueries()) {
                if (isOverride && out.containsKey(q.getName())) {
                    LOG.info("  override '{}' from {}", q.getName(), file.getName());
                }
                out.put(q.getName(), q.getQuery());
            }
        } catch (Exception e) {
            LOG.warn("XmlQueryLoader: failed to parse {}: {}", file.getName(), e.getMessage());
        }
    }
}
