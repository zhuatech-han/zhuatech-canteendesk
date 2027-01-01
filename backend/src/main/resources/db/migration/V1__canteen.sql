CREATE TABLE account (
 id int primary key auto_increment, login varchar(32) unique not null, label varchar(48) not null, passhash varchar(100) not null,
 kind varchar(12) not null, dept varchar(48) default '', tier varchar(16) default '普通', balance bigint not null default 0,
 revision int default 1, enabled int default 1, created datetime not null, check(balance>=0)
);
CREATE TABLE policy (
 id int primary key, days int, daily int, weekly int, minutes int, opening varchar(5), closing varchar(5), discount int, approval int, refund int, revision int default 1
);
INSERT INTO policy VALUES(1,14,3,12,15,'00:00','23:59',85,0,100,1);
CREATE TABLE meal (
 id int primary key auto_increment, title varchar(32) not null unique, weekdays varchar(7) not null, capacity int not null, cutoff varchar(5), cancelat varchar(5), pickup varchar(5), finish varchar(5), counter varchar(40), revision int default 1
);
INSERT INTO meal VALUES (1,'午餐','12345',100,'10:00','09:30','11:00','13:30','一号窗口',1),(2,'晚餐','1234567',60,'16:00','15:30','17:00','19:30','二号窗口',1);
CREATE TABLE pause_day (meal int references meal(id),day date, primary key(meal,day));
CREATE TABLE dish (
 id int primary key auto_increment, meal int not null, title varchar(40),price bigint, weekend bigint, capacity int, enabled int default 1, revision int default 1, unique(meal,title), foreign key(meal) references meal(id)
);
INSERT INTO dish(meal,title,price,weekend,capacity) VALUES (1,'香菇滑鸡饭',1600,1800,60),(1,'番茄炖牛腩',2200,2200,40),(1,'芹菜香干',600,600,50),(2,'笋干烧肉饭',1800,2000,40),(2,'时蔬豆腐煲',1200,1200,30),(2,'冬瓜排骨汤',500,500,30);
CREATE TABLE booking (
 id int primary key auto_increment, employee int not null, actor int not null, day date not null, meal int not null, title varchar(32), dept varchar(48), counter varchar(40), pickup varchar(5), finish varchar(5),cancelat varchar(5),
 total bigint, rate int, due bigint, returned bigint default 0, refund int, approval int,
 parking varchar(32), memo varchar(80),state varchar(16), code varchar(24) unique, created datetime, expires datetime, paid datetime, collected datetime,updated datetime, revision int default 1,
 foreign key(employee) references account(id),foreign key(meal) references meal(id),
 index(day,meal,state),index(employee,day,state),index(state,expires)
);
CREATE TABLE item (booking int,dish int,title varchar(40),price bigint,qty int, primary key(booking,dish),foreign key(booking) references booking(id));
CREATE TABLE ledger (
 id int primary key auto_increment,employee int,actor int,operation varchar(16),delta bigint,balance bigint,booking int,created datetime,memo varchar(80), unique(booking,operation),foreign key(employee) references account(id)
);
CREATE TABLE watch (employee int,day date,meal int,primary key(employee,day,meal));
CREATE TABLE notice (id int primary key auto_increment,recipient int,content varchar(240),created datetime,reminder int unique,index(recipient,id));
CREATE TABLE audit (id int primary key auto_increment,actor varchar(32),event varchar(32),target varchar(128),result varchar(12),created datetime);
CREATE TABLE request_log (token varchar(48) primary key, actor int, fingerprint varchar(64), ref int);
