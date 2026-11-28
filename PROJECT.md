The goal of this project is to create a plugin for the JetBrains PyCharm IDE that supports the Cheetah template engine.

Details about the Cheetah template engine can be found at https://cheetahtemplate.org/. The User's Guide can be found at https://cheetahtemplate.org/users_guide/index.html

The plugin should support syntax highlighting, code completion, and error highlighting for Cheetah templates. It should also provide navigation features such as jumping to template definitions and references, and support for code refactoring operations like renaming variables and methods.

Template names end with `.tmpl`. They may include other templates, whose names end with `.inc`. A sample template can be found at https://github.com/weewx/weewx/blob/master/src/weewx_data/skins/Seasons/index.html.tmpl

## Version 0.2.0

This version should support reformatting of the code. 