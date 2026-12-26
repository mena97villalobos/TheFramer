# third_party

`maven/` holds [ComposeDesignSystem](maven/com/mena97villalobos/designsystem) 2.2.4, the theme and components the app
is drawn with: the compiled Android libraries exactly as published, with their checksums in the `.module` files. It has
the same author as this app and is under the Apache License 2.0. Its source is not public yet, and it is in no public
package registry, so it is here to let anybody build the app without an account anywhere.

Its fonts (IBM Plex Sans and Mono, Inter, JetBrains Mono, Source Serif 4) are under the SIL Open Font License 1.1;
the text is in `shared/src/androidMain/assets/licences/ofl-1.1.txt` and in the app under Settings.

To move to another version, add its files next to these, change `designsystem` in `gradle/libs.versions.toml` and
delete the old ones.
