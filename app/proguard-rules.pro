# Release shrinking rules. Libraries bring their own consumer rules; these cover
# what Leafline itself reads or writes by reflection.

# Saved catalogs are stored as Gson JSON, which maps fields by name. Renaming or
# removing them would lose every catalog a reader has added.
-keepclassmembers class com.jdluu.leafline.opds.model.OpdsFeedSource {
    <fields>;
    <init>(...);
}
