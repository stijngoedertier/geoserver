/* (c) 2014 - 2026 Open Source Geospatial Foundation - all rights reserved
 * (c) 2001 - 2013 OpenPlans
 * This code is licensed under the GPL 2.0 license, available at the root
 * application directory.
 */

package org.geoserver.wms.map;

import static org.junit.Assert.*;

import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import javax.imageio.ImageIO;
import org.geoserver.catalog.Catalog;
import org.geoserver.catalog.CatalogBuilder;
import org.geoserver.catalog.CoverageInfo;
import org.geoserver.catalog.CoverageStoreInfo;
import org.geoserver.catalog.LayerInfo;
import org.geoserver.catalog.NamespaceInfo;
import org.geoserver.catalog.StyleInfo;
import org.geoserver.catalog.WorkspaceInfo;
import org.geoserver.data.test.SystemTestData;
import org.geoserver.wms.WMSTestSupport;
import org.geotools.image.test.ImageAssert;
import org.junit.Test;
import org.springframework.mock.web.MockHttpServletResponse;

public class GeoTiffGetMapReprojectedTest extends WMSTestSupport {

    private static final String WS_NAME = "lu";
    private static final String NS_URI = "http://geoserver.org/lu";
    private static final String STORE_NAME = "lu_gwp_rv_raster";
    private static final String LAYER_NAME = "lu_gwp_rv_raster";
    private static final String GEOTIFF_URL =
            "./src/test/resources/org/geoserver/wms/map/lu_gwp_rv_raster_epsg31370.tif";
    private static final int MAP_WIDTH = 1866;
    private static final int MAP_HEIGHT = 715;
    private static final String CRS = "EPSG:3812";
    private static final String BBOX = "674603.4555915656,674207.4875832762," + "674836.7055915656,674296.8625832762";

    private static final String REFERENCE_IMAGE_PATH =
            "./src/test/resources/org/geoserver/wms/map/lu_gwp_rv_raster_epsg3812-expected.png";

    private static final String ACTUAL_IMAGE_PATH =
            "./src/test/resources/org/geoserver/wms/map/lu_gwp_rv_raster_epsg3812-actual.png";

    @Override
    protected void onSetUp(SystemTestData testData) throws Exception {
        Catalog catalog = getCatalog();

        // Workspace + namespace
        WorkspaceInfo ws = catalog.getFactory().createWorkspace();
        ws.setName(WS_NAME);
        catalog.add(ws);

        NamespaceInfo ns = catalog.getFactory().createNamespace();
        ns.setPrefix(WS_NAME);
        ns.setURI(NS_URI);
        catalog.add(ns);

        // Coverage store
        CoverageStoreInfo store = catalog.getFactory().createCoverageStore();
        store.setWorkspace(ws);
        store.setName(STORE_NAME);
        store.setType("GeoTIFF");
        store.setEnabled(true);
        store.setURL(GEOTIFF_URL);
        catalog.add(store);

        // Coverage + layer
        CatalogBuilder builder = new CatalogBuilder(catalog);
        builder.setStore(store);
        builder.setWorkspace(ws);

        CoverageInfo coverage = builder.buildCoverage();
        coverage.setName(LAYER_NAME);
        coverage.setEnabled(true);
        catalog.add(coverage);

        LayerInfo layer = builder.buildLayer(coverage);
        layer.setName(LAYER_NAME);
        layer.setEnabled(true);

        StyleInfo rasterStyle = catalog.getStyleByName("raster");
        if (rasterStyle != null) {
            layer.setDefaultStyle(rasterStyle);
        }
        catalog.add(layer);
    }

    @Test
    public void testGetMapEPSG3812MatchesReference() throws Exception {

        String path = buildGetMapPath();
        MockHttpServletResponse response = getAsServletResponse(path);

        byte[] body = response.getContentAsByteArray();
        assertNotNull("Response body must not be null", body);
        assertTrue("Response body must not be empty", body.length > 0);

        String content = new String(body);
        if (content.contains("Exception")) {
            System.out.println("Response content: " + content);
        }

        BufferedImage actual;
        try (InputStream in = new java.io.ByteArrayInputStream(body)) {
            actual = ImageIO.read(in);
        }
        assertNotNull("Response could not be decoded as an image", actual);

        assertEquals("Image width must match requested width", MAP_WIDTH, actual.getWidth());
        assertEquals("Image height must match requested height", MAP_HEIGHT, actual.getHeight());

        assertNoOffset(actual);

        // save the actual image for debugging
        saveImage(actual, ACTUAL_IMAGE_PATH);

        // only the following fails
        ImageAssert.assertEquals(new File(REFERENCE_IMAGE_PATH), actual, 0);
    }

    private static String buildGetMapPath() {
        return "ows?" + "SERVICE=WMS"
                + "&VERSION=1.3.0"
                + "&REQUEST=GetMap"
                + "&FORMAT=image%2Fpng"
                + "&TRANSPARENT=true"
                + "&layers="
                + WS_NAME + "%3A" + LAYER_NAME + "&STYLES=raster"
                + "&CRS="
                + CRS.replace(":", "%3A") + "&WIDTH="
                + MAP_WIDTH + "&HEIGHT="
                + MAP_HEIGHT + "&BBOX="
                + BBOX;
    }

    public static void assertNoOffset(BufferedImage image) {
        int minX = image.getRaster().getMinX();
        int minY = image.getRaster().getMinY();
        if (minX != 0 || minY != 0) {
            throw new AssertionError("BufferedImage raster has unexpected offset: (" + minX + ", " + minY + ")");
        }
    }

    private static void saveImage(BufferedImage image, String path) {
        try {
            File out = new File(path);
            out.getParentFile().mkdirs();
            ImageIO.write(image, "PNG", out);
        } catch (IOException e) {
            System.err.println("Could not save image: " + e.getMessage());
        }
    }
}
