package com.botree.agent.util;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.JavaType;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.xml.bind.JAXBContext;
import org.apache.poi.util.IOUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.*;
import java.net.URI;
import java.net.URLConnection;
import java.nio.charset.StandardCharsets;
import java.text.ParseException;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;

/** Shared serialization / compression / date utilities. */
public final class Fn {

    private static final Logger LOG = LoggerFactory.getLogger(Fn.class);

    private Fn() {}

    public static <T> Object fromXML(final String xml, final Class<T> type) {
        try {
            var reader = new StringReader(xml);
            var jaxbContext = JAXBContext.newInstance(type);
            var unmarshaller = jaxbContext.createUnmarshaller();
            return unmarshaller.unmarshal(reader);
        } catch (Exception e) {
            throw new ServiceException(e);
        }
    }

    public static String compress(final Object data) {
        var mapper = new ObjectMapper();
        mapper.setSerializationInclusion(JsonInclude.Include.NON_NULL);
        try (var out = new ByteArrayOutputStream();
             var gzip = new GZIPOutputStream(out)) {
            var osw = new OutputStreamWriter(gzip, StandardCharsets.UTF_8);
            osw.write(mapper.writeValueAsString(data));
            osw.close();
            return Base64.getEncoder().encodeToString(out.toByteArray());
        } catch (IOException e) {
            throw new ServiceException("compress exception ::", e);
        }
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    public static <T> T decompress(final String input, final Class clazz, final Boolean isList) {
        var mapper = new ObjectMapper();
        mapper.configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false);
        var builder = new StringBuilder();
        try (var is = new ByteArrayInputStream(Base64.getDecoder().decode(input));
             var gis = new GZIPInputStream(is)) {
            var data = new byte[StringConstants.BUFFER_SIZE];
            int bytesRead;
            while ((bytesRead = gis.read(data)) != -1) {
                builder.append(new String(data, 0, bytesRead));
            }
            if (Boolean.TRUE.equals(isList)) {
                JavaType collectionType = mapper.getTypeFactory().constructCollectionType(List.class, clazz);
                return mapper.readValue(builder.toString(), collectionType);
            } else {
                return (T) mapper.readValue(builder.toString(), clazz);
            }
        } catch (Exception e) {
            throw new ServiceException("decompress exception :: ", e);
        }
    }

    @SuppressWarnings("rawtypes")
    public static List convertFromJsonValue(final String data) {
        if (data != null && !data.isEmpty()) {
            try { return new ObjectMapper().readValue(data, new TypeReference<>() {}); }
            catch (Exception e) { LOG.error("json parser exception from json value :: ", e); }
        }
        return new ArrayList();
    }

    @SuppressWarnings("rawtypes")
    public static String convertToJsonValue(final List list) {
        if (list != null && !list.isEmpty()) {
            try { return new ObjectMapper().writeValueAsString(list); }
            catch (Exception e) { LOG.error("json parser exception to json value :: ", e); }
        }
        return null;
    }

    public static String convertObjectToJson(final Object obj) {
        try { return new ObjectMapper().writeValueAsString(obj); }
        catch (JsonProcessingException e) { LOG.error("convert object to json value parser exception :: ", e); }
        return null;
    }

    public static byte[] convertFileToByteArray(final URI uri) throws IOException {
        InputStream in = new FileInputStream(uri.getPath());
        return IOUtils.toByteArray(in);
    }

    public static String convertMimeType(final URI uri) {
        var file = new File(uri.getPath());
        var fileNameMap = URLConnection.getFileNameMap();
        return fileNameMap.getContentTypeFor(file.getName());
    }

    public static String convertDateFormat(final String date) {
        String formattedDate = null;
        var dateFormat1 = new SimpleDateFormat(StringConstants.DATE_FORMAT);
        var dateFormat2 = new SimpleDateFormat(StringConstants.DATE_PATTERN);
        try { formattedDate = dateFormat2.format(dateFormat1.parse(date)); }
        catch (ParseException e) { LOG.error("Exception in date conversion", e); }
        return formattedDate;
    }
}
