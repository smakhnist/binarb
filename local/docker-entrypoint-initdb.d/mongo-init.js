db = db.getSiblingDB('binarb');
db.createUser(
  {
    user: 'binarb_user',
    pwd: 'binarb_user',
    roles: [{ role: 'readWrite', db: 'binarb' }],
  },
);

db = db.getSiblingDB('binarb-test');
db.createUser(
  {
    user: 'binarb_test_user',
    pwd: 'binarb_test_user',
    roles: [{ role: 'readWrite', db: 'binarb-test' }],
  },
);