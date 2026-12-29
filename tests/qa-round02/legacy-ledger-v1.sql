CREATE TABLE live(slot INTEGER PRIMARY KEY CHECK(slot=1),id TEXT,mode TEXT,subject TEXT,work INTEGER,brk INTEGER,rounds INTEGER,start INTEGER,saved INTEGER,anchor INTEGER,boot TEXT,paused INTEGER);
CREATE TABLE journal(id TEXT PRIMARY KEY,start INTEGER,ended INTEGER,day TEXT,subject TEXT,mode TEXT,study INTEGER,result TEXT);
CREATE INDEX journal_days ON journal(day);
CREATE INDEX journal_ends ON journal(ended);
CREATE TABLE plans(id INTEGER PRIMARY KEY,subject TEXT NOT NULL,day TEXT NOT NULL,goal INTEGER NOT NULL);
