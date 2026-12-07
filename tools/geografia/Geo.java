import java.sql.*;
import java.io.*;
import java.util.*;
public class Geo {
  public static void main(String[] a) throws Exception {
    String[] ST = {"REGISTERED","VALIDATED_BY_STATION","UNDER_INVESTIGATION","INTERVENTION_SCHEDULED","REFERRED_TO_PROSECUTOR","RESOLVED","ARCHIVED"};
    try (Connection c = DriverManager.getConnection("jdbc:oracle:thin:@//localhost:1521/FREEPDB1", "u_analyst01", System.getenv("PW"));
         PrintWriter out = new PrintWriter(new FileWriter("geo_data.tsv"))) {
      List<Object[]> sec = new ArrayList<>();
      try (CallableStatement cs = c.prepareCall("{ ? = call sigdae.pkg_crime_analytics.sector_polygons }")) {
        cs.registerOutParameter(1, Types.REF_CURSOR); cs.execute();
        try (ResultSet rs = (ResultSet) cs.getObject(1)) { while (rs.next()) sec.add(new Object[]{rs.getLong(1), rs.getString(2), rs.getLong(3), rs.getString(4)}); }
      }
      out.println("S\tid\tnombre\testacion\tgeojson");
      for (Object[] s : sec) out.println("S\t" + s[0] + "\t" + s[1] + "\t" + s[2] + "\t" + ((String) s[3]).replaceAll("\s+", ""));
      int n = 0;
      try (CallableStatement cs = c.prepareCall("{ ? = call sigdae.pkg_crime_analytics.area_complaints(?,?,?,?,?,?,?,?,?,?) }")) {
        for (Object[] s : sec) {
          for (String st : ST) {
            cs.registerOutParameter(1, Types.REF_CURSOR);
            cs.setDouble(2, -13); cs.setDouble(3, -78); cs.setDouble(4, -11); cs.setDouble(5, -76);
            cs.setNull(6, Types.NUMERIC); cs.setString(7, st); cs.setNull(8, Types.TIMESTAMP); cs.setNull(9, Types.TIMESTAMP);
            cs.setLong(10, (Long) s[0]); cs.setInt(11, 50);
            cs.execute();
            try (ResultSet rs = (ResultSet) cs.getObject(1)) { while (rs.next()) { out.println("C\t" + rs.getLong("COMPLAINT_ID") + "\t" + s[0] + "\t" + rs.getDouble("LATITUDE") + "\t" + rs.getDouble("LONGITUDE")); n++; } }
          }
        }
      }
      System.out.println("sectores " + sec.size() + " denuncias leidas " + n);
    }
  }
}
