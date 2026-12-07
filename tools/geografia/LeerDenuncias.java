import java.sql.*;
import java.io.*;
import java.util.*;
/** Solo lectura, como u_analyst01: id de cada denuncia y su sector (v_complaint_summary + sector_polygons). */
public class LeerDenuncias {
  public static void main(String[] a) throws Exception {
    try (Connection c = DriverManager.getConnection("jdbc:oracle:thin:@//localhost:1521/FREEPDB1", "u_analyst01", System.getenv("PW"));
         PrintWriter out = new PrintWriter(new FileWriter(a[0]))) {
      Map<String, Long> id = new HashMap<>();
      try (CallableStatement cs = c.prepareCall("{ ? = call sigdae.pkg_crime_analytics.sector_polygons }")) {
        cs.registerOutParameter(1, Types.REF_CURSOR); cs.execute();
        try (ResultSet rs = (ResultSet) cs.getObject(1)) { while (rs.next()) id.put(rs.getString(2), rs.getLong(1)); }
      }
      int n = 0, sin = 0;
      try (Statement st = c.createStatement(); ResultSet rs = st.executeQuery(
          "SELECT complaint_id, sector_name, status FROM sigdae.v_complaint_summary ORDER BY complaint_id")) {
        while (rs.next()) {
          Long s = id.get(rs.getString(2));
          if (s == null) { sin++; continue; }
          out.println(rs.getLong(1) + "\t" + s + "\t" + rs.getString(3)); n++;
        }
      }
      System.out.println("sectores " + id.size() + " denuncias " + n + " sin sector reconocido " + sin);
    }
  }
}
